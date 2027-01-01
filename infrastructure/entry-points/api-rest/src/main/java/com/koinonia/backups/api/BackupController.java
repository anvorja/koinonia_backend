package com.koinonia.backups.api;

import com.koinonia.access.Identity;
import com.koinonia.backups.model.BackupEvent;
import com.koinonia.backups.model.BackupException;
import com.koinonia.backups.model.CopyRequest;
import com.koinonia.backups.model.DeviceAnswer;
import com.koinonia.backups.model.DeviceKey;
import com.koinonia.backups.model.MadeCopy;
import com.koinonia.backups.usecase.KeepBackupsUseCase;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.Principal;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Copies of all the data. Bytes travel as base64url, which is what the browsers use for the keys of the devices. */
@RestController
@RequestMapping("/api/v1/admin/backups")
class BackupController {
    private final KeepBackupsUseCase keep;

    BackupController(KeepBackupsUseCase keep) {
        this.keep = keep;
    }

    @GetMapping
    StateResponse read(Principal principal) {
        final KeepBackupsUseCase.State state = keep.read(principal.getName());
        return new StateResponse(state.ready(), state.codeUntil(),
                state.devices().stream().map(each -> new DeviceResponse(each.id(), each.name(), each.createdAt(),
                        each.usableFrom(), each.lastUsedAt())).toList(), state.permitUntil(),
                state.request() == null ? null : NumberResponse.of(state.request()), state.nextAt());
    }

    @GetMapping("/history")
    List<EventResponse> history(Principal principal) {
        final KeepBackupsUseCase.History history = keep.history(principal.getName());
        return history.events().stream().filter(each -> each.kind() != BackupEvent.Kind.COPY_DELIVERED)
                .map(each -> EventResponse.of(history, each)).toList();
    }

    @PostMapping("/devices/question")
    QuestionResponse askDevice(Principal principal) {
        return QuestionResponse.of(keep.askDevice(principal.getName()));
    }

    @PostMapping("/devices")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void addDevice(Principal principal, @RequestBody NewDevice body) {
        keep.addDevice(principal.getName(), body.name(), body.signed(),
                new DeviceAnswer(bytes(body.clientData()), bytes(body.deviceData())),
                new DeviceKey.PublicKeyData(bytes(body.publicKey()), body.algorithm()));
    }

    @DeleteMapping("/devices/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeDevice(Principal principal, @PathVariable UUID id) {
        keep.removeDevice(principal.getName(), id);
    }

    @PostMapping("/permit/question")
    QuestionResponse askPermit(Principal principal) {
        return QuestionResponse.of(keep.askPermit(principal.getName()));
    }

    @PostMapping("/permit")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void permit(Principal principal, @RequestBody Permit body) {
        keep.permit(principal.getName(), bytes(body.handle()),
                new DeviceAnswer(bytes(body.clientData()), bytes(body.deviceData())), bytes(body.signature()));
    }

    /** From the computer that will download. */
    @PostMapping("/request")
    NumberResponse request(Principal principal) {
        return NumberResponse.of(keep.request(principal.getName()));
    }

    /** For the app: it says from where it was asked, never the number. */
    @GetMapping("/request")
    WaitingResponse waiting(Principal principal) {
        return new WaitingResponse(keep.waiting(principal.getName()).map(RequestResponse::of).orElse(null));
    }

    @DeleteMapping("/request")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(Principal principal) {
        keep.cancel(principal.getName());
    }

    @PostMapping("/request/question")
    QuestionResponse askApproval(Principal principal) {
        return QuestionResponse.of(keep.askApproval(principal.getName()));
    }

    @PostMapping("/request/{id}/approval")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void approve(Principal principal, @PathVariable UUID id, @RequestBody Approval body) {
        keep.approve(principal.getName(), id, body.number(), bytes(body.handle()),
                new DeviceAnswer(bytes(body.clientData()), bytes(body.deviceData())), bytes(body.signature()));
    }

    @DeleteMapping("/permit")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void forbid(Principal principal) {
        keep.forbid(principal.getName());
    }

    /** The copy is complete before the first byte is sent: one that fails is an error, never half a file. */
    @PostMapping("/copies")
    void make(Principal principal, @RequestBody FileName body, HttpServletResponse response) throws IOException {
        final KeepBackupsUseCase.Ready ready = keep.make(principal.getName(), body.name());
        try (MadeCopy file = ready.file()) {
            response.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            response.setContentLengthLong(file.size());
            file.writeTo(response.getOutputStream());
            response.flushBuffer();
            keep.delivered(ready.copy());
        }
    }

    private static byte[] bytes(String text) {
        try {
            return Base64.getUrlDecoder().decode(text == null ? "" : text);
        } catch (IllegalArgumentException malformed) {
            final BackupException refused = BackupException.notProved();
            refused.initCause(malformed);
            throw refused;
        }
    }

    private static String text(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    record NewDevice(String name, boolean signed, String clientData, String deviceData, String publicKey,
                     int algorithm) {
    }

    record Permit(String handle, String clientData, String deviceData, String signature) {
    }

    /** @param number the one that the computer shows */
    record Approval(String number, String handle, String clientData, String deviceData, String signature) {
    }

    record NumberResponse(String number, Instant until) {
        static NumberResponse of(CopyRequest request) {
            return new NumberResponse(request.number(), request.until());
        }
    }

    record RequestResponse(UUID id, String browser, String system, String address, Instant askedAt, Instant until) {
        static RequestResponse of(CopyRequest request) {
            return new RequestResponse(request.id(), request.origin().browser(), request.origin().system(),
                    request.origin().address(), request.askedAt(), request.until());
        }
    }

    /** @param request {@code null} when nothing waits */
    record WaitingResponse(RequestResponse request) {
    }

    /** @param usableFrom a new one may have to wait */
    record DeviceResponse(UUID id, String name, Instant createdAt, Instant usableFrom, Instant lastUsedAt) {
    }

    /** @param name with which they will keep it */
    record FileName(String name) {
    }

    record CopyResponse(String name, long size, String digest, boolean delivered) {
        static CopyResponse of(KeepBackupsUseCase.History history, BackupEvent event) {
            return event.file() == null ? null : new CopyResponse(event.file().name(), event.file().size(),
                    event.file().digest(), history.delivered(event));
        }
    }

    /** @param code tells apart people with the same name */
    record EventResponse(UUID id, BackupEvent.Kind kind, Instant at, String by, String code, String device,
                         String browser, String system, String address, CopyResponse copy) {
        static EventResponse of(KeepBackupsUseCase.History history, BackupEvent event) {
            final Identity who = history.people().get(event.madeBy());
            return new EventResponse(event.id(), event.kind(), event.at(), who == null ? null : who.displayName(),
                    who == null ? null : who.code(), event.device(), event.origin().browser(),
                    event.origin().system(), event.origin().address(), CopyResponse.of(history, event));
        }
    }

    record StateResponse(boolean ready, Instant codeUntil, List<DeviceResponse> devices, Instant permitUntil,
                         NumberResponse request, Instant nextAt) {
    }

    /** @param account the browser asks for one; it says nothing about the person */
    record QuestionResponse(String challenge, String site, String account, List<String> handles) {
        static QuestionResponse of(KeepBackupsUseCase.Question question) {
            final byte[] account = ByteBuffer.allocate(2 * Long.BYTES)
                    .putLong(question.accountId().getMostSignificantBits())
                    .putLong(question.accountId().getLeastSignificantBits()).array();
            return new QuestionResponse(text(question.challenge()), question.site(), text(account),
                    question.handles().stream().map(BackupController::text).toList());
        }
    }
}

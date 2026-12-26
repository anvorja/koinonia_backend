package com.koinonia.notices.api;

import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.model.Notice;
import com.koinonia.notices.usecase.ReadNoticesUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/notices")
class NoticeController {
    private final ReadNoticesUseCase readNotices;

    NoticeController(ReadNoticesUseCase readNotices) {
        this.readNotices = readNotices;
    }

    @GetMapping
    InboxResponse view(Principal principal) {
        final ReadNoticesUseCase.Inbox inbox = readNotices.view(principal.getName());
        return new InboxResponse(inbox.unread(), inbox.notices().stream().map(NoticeResponse::of).toList());
    }

    @PutMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markRead(Principal principal, @Valid @RequestBody ReadRequest request) {
        readNotices.markRead(principal.getName(), request.until());
    }

    record InboxResponse(int unread, List<NoticeResponse> notices) {
    }

    record NoticeResponse(UUID id, NoticeKind kind, String title, String text, Instant createdAt, boolean read) {
        static NoticeResponse of(Notice notice) {
            return new NoticeResponse(notice.id(), notice.kind(), notice.kind().title(), notice.kind().text(),
                    notice.createdAt(), notice.isRead());
        }
    }

    /** @param until when the newest one that the person saw was sent */
    record ReadRequest(@NotNull(message = "Falta la fecha del último aviso.") Instant until) {
    }
}

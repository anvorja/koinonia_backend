package com.koinonia.people.api;

import com.koinonia.people.model.Membership;
import com.koinonia.people.model.RecordExport;
import com.koinonia.people.usecase.ExportRecordsUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lists of people that leave the application, only for the office and with a reason. */
@RestController
@RequestMapping("/api/v1/admin/record-exports")
class ExportController {
    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ExportRecordsUseCase exports;

    ExportController(ExportRecordsUseCase exports) {
        this.exports = exports;
    }

    @PostMapping
    ResponseEntity<byte[]> export(Principal principal, @Valid @RequestBody ExportBody body) {
        final byte[] file = exports.export(principal.getName(), body.reason(), body.memberships(), body.fields());
        return ResponseEntity.ok().contentType(XLSX).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("personas.xlsx").build().toString())
                .body(file);
    }

    @GetMapping
    List<ExportResponse> latest(Principal principal) {
        return exports.latest(principal.getName()).stream().map(ExportResponse::of).toList();
    }

    record ExportBody(String reason, @NotNull(message = "Elige al menos una membresía.") Set<Membership> memberships,
                      @NotNull(message = "Indica los datos que necesitas.") Set<RecordExport.Field> fields) {
    }

    /** @param people how many; who they were stays in the evidence */
    record ExportResponse(UUID id, String reason, Set<Membership> memberships, Set<RecordExport.Field> fields,
                          int people, int leftOut, String by, Instant exportedAt) {
        static ExportResponse of(ExportRecordsUseCase.Done done) {
            final RecordExport export = done.export();
            return new ExportResponse(export.id(), export.reason(), export.memberships(), export.fields(),
                    export.people().size(), export.leftOut(), done.by() == null ? null : done.by().displayName(),
                    export.exportedAt());
        }
    }
}

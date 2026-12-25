package com.koinonia.people.api;

import com.koinonia.people.model.ImportJob;
import com.koinonia.people.model.ImportReview;
import com.koinonia.people.model.RecordFacts;
import com.koinonia.people.usecase.ImportPeopleUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Uploading leaves everything as it was; only confirming brings the people. */
@RestController
@RequestMapping("/api/v1/admin/import-jobs")
class ImportController {
    private final ImportPeopleUseCase imports;

    ImportController(ImportPeopleUseCase imports) {
        this.imports = imports;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<JobResponse> upload(Principal principal, @RequestPart("file") MultipartFile file)
            throws IOException {
        final ImportJob job = imports.upload(principal.getName(), file.getOriginalFilename(), file.getBytes());
        return ResponseEntity.created(URI.create("/api/v1/admin/import-jobs/" + job.id())).body(JobResponse.of(job));
    }

    @GetMapping
    List<JobResponse> latest(Principal principal) {
        return imports.latest(principal.getName()).stream().map(JobResponse::of).toList();
    }

    @GetMapping("/{id}")
    ViewResponse view(Principal principal, @PathVariable UUID id) {
        return ViewResponse.of(imports.view(principal.getName(), id));
    }

    @PostMapping("/{id}/confirm")
    JobResponse confirm(Principal principal, @PathVariable UUID id, @Valid @RequestBody ConfirmBody body) {
        return JobResponse.of(imports.confirm(principal.getName(), id, body.review(), body.approvedRows()));
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> discard(Principal principal, @PathVariable UUID id) {
        imports.discard(principal.getName(), id);
        return ResponseEntity.noContent().build();
    }

    /** @param approvedRows rows that change a record, or may repeat a person, and are wanted anyway */
    record ConfirmBody(@NotBlank(message = "Revisa el archivo antes de confirmar.") String review,
                       @NotNull(message = "Indica las filas aprobadas.") Set<Integer> approvedRows) {
    }

    record JobResponse(UUID id, String fileName, ImportJob.Status status, List<String> ignoredColumns,
                       Instant createdAt, Instant finishedAt, ImportJob.Totals totals) {
        static JobResponse of(ImportJob job) {
            return new JobResponse(job.id(), job.fileName(), job.status(), job.ignoredColumns(), job.createdAt(),
                    job.finishedAt(), job.totals());
        }
    }

    /** @param review must come back when confirming; null once it finished */
    record ViewResponse(JobResponse job, String review, List<RowResponse> rows, List<ImportJob.RowResult> results) {
        static ViewResponse of(ImportPeopleUseCase.View view) {
            return new ViewResponse(JobResponse.of(view.job()),
                    view.job().status() == ImportJob.Status.PENDING ? view.review().fingerprint() : null,
                    view.review().rows().stream().map(RowResponse::of).toList(), view.results());
        }
    }

    record RowResponse(int number, String sourceCode, String name, LocalDate birthDate,
                       ImportReview.Status status, List<String> problems, List<RecordFacts.Difference> differences,
                       List<ImportReview.Match> matches) {
        static RowResponse of(ImportReview.ReviewedRow reviewed) {
            return new RowResponse(reviewed.row().number(), reviewed.row().sourceCode(), reviewed.row().label(),
                    reviewed.row().facts() == null ? null : reviewed.row().facts().birthDate(), reviewed.status(),
                    reviewed.row().problems(), reviewed.differences(), reviewed.matches());
        }
    }
}

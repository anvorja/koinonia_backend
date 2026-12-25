package com.koinonia.people.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.people.model.ImportJob;
import com.koinonia.people.model.ImportJob.Outcome;
import com.koinonia.people.model.ImportJob.RowResult;
import com.koinonia.people.model.ImportReview;
import com.koinonia.people.model.ImportReview.ReviewedRow;
import com.koinonia.people.model.ImportRow;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.PeopleException;
import com.koinonia.people.model.PeopleSheet;
import com.koinonia.people.model.RecordChange;
import com.koinonia.people.model.RecordFacts;
import com.koinonia.people.model.gateways.ImportRepository;
import com.koinonia.people.model.gateways.OfficialRecordRepository;
import com.koinonia.people.model.gateways.PeopleSheetReader;
import com.koinonia.shared.UnitOfWork;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Brings people from a file in two steps: first someone looks at what would happen, and only then it happens. It
 * creates neither accounts nor permissions, and shows nobody to the community.
 */
public class ImportPeopleUseCase {
    private static final int SHOWN = 20;

    private final People people;
    private final OfficialRecordRepository records;
    private final ImportRepository imports;
    private final PeopleSheetReader reader;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ImportPeopleUseCase(People people, OfficialRecordRepository records, ImportRepository imports,
                               PeopleSheetReader reader, UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.records = records;
        this.imports = imports;
        this.reader = reader;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** Leaves the file waiting for a decision. */
    public ImportJob upload(String subject, String fileName, byte[] content) {
        final Identity keeper = people.recordKeeper(subject);
        final PeopleSheet sheet = reader.read(content);
        final Instant now = clock.instant();
        final List<ImportRow> rows = sheet.understand(day(now));
        final ImportJob job =
                ImportJob.open(fileName, hash(content), sheet.ignoredHeaders(), keeper.id(), now);
        return unitOfWork.run(() -> {
            imports.expire(now.minus(ImportJob.REVIEW_TIME), now);
            imports.add(job, rows);
            return job;
        });
    }

    public List<ImportJob> latest(String subject) {
        people.recordKeeper(subject);
        return imports.findLatest(SHOWN);
    }

    /** While it waits, the comparison is made again each time. */
    public View view(String subject, UUID id) {
        final Identity keeper = people.recordKeeper(subject);
        final ImportJob job = imports.find(id).orElseThrow(PeopleException::importNotFound);
        return job.status() == ImportJob.Status.PENDING
                ? new View(job, review(keeper, id), List.of())
                : new View(job, new ImportReview(List.of()), imports.results(id));
    }

    /**
     * @param reviewed fingerprint of the review that the keeper saw
     * @param approved rows that change a record or may repeat a person, and the keeper wants anyway
     */
    public ImportJob confirm(String subject, UUID id, String reviewed, Set<Integer> approved) {
        final Identity keeper = people.recordKeeper(subject);
        return unitOfWork.run(() -> {
            final Instant now = clock.instant();
            final ImportJob job =
                    imports.lock(id).orElseThrow(PeopleException::importNotFound).requirePending(now);
            final ImportReview review = review(keeper, id);
            if (!review.fingerprint().equals(reviewed)) {
                throw PeopleException.importOutdated();
            }
            final List<RowResult> results = review.rows().stream()
                    .map(row -> apply(row, approved.contains(row.row().number()), job, keeper, now)).toList();
            final ImportJob done =
                    job.finish(ImportJob.Status.CONFIRMED, ImportJob.Totals.of(results), now);
            imports.finish(done, keeper.id(), results);
            return done;
        });
    }

    public void discard(String subject, UUID id) {
        final Identity keeper = people.recordKeeper(subject);
        unitOfWork.run(() -> {
            final Instant now = clock.instant();
            final ImportJob job =
                    imports.lock(id).orElseThrow(PeopleException::importNotFound).requirePending(now);
            imports.finish(job.finish(ImportJob.Status.DISCARDED, null, now), keeper.id(), List.of());
            return job;
        });
    }

    private RowResult apply(ReviewedRow reviewed, boolean approved, ImportJob job, Identity keeper, Instant now) {
        final ImportRow row = reviewed.row();
        final Outcome outcome = reviewed.outcome(approved);
        final OfficialRecord next = switch (outcome) {
            case CREATED -> OfficialRecord.empty(null, row.sourceCode()).next(row.facts());
            case UPDATED -> reviewed.current().next(reviewed.current().facts().updatedWith(row.facts()));
            case SKIPPED, REJECTED -> null;
        };
        if (next != null && !records.save(new RecordChange(next,
                "Importación de " + job.fileName() + ", fila " + row.number(), keeper.id(), now),
                next.version() - 1)) {
            throw PeopleException.importOutdated();
        }
        return new RowResult(row.number(), row.sourceCode(), outcome, next == null ? null : next.id(),
                row.problems());
    }

    private ImportReview review(Identity keeper, UUID id) {
        final List<ImportRow> rows = imports.rows(id);
        final List<ImportRow> usable = rows.stream().filter(ImportRow::isUsable).toList();
        final List<RecordFacts> facts = usable.stream().map(ImportRow::facts).toList();
        final List<OfficialRecord> existing =
                records.findCandidates(usable.stream().map(ImportRow::sourceCode).toList(), facts);
        return ImportReview.of(rows, existing, keeper.id(), day(clock.instant()));
    }

    private static LocalDate day(Instant now) {
        return LocalDate.ofInstant(now, ViewCommunityProfileUseCase.CHURCH_ZONE);
    }

    private static String hash(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** @param results what happened, once it was confirmed */
    public record View(ImportJob job, ImportReview review, List<RowResult> results) {
    }
}

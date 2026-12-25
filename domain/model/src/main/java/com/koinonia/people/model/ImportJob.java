package com.koinonia.people.model;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One loading of a file. Nobody gets a record until someone confirms it.
 *
 * @param contentHash identifies the exact file
 * @param totals      null until it finishes
 */
public record ImportJob(UUID id, String fileName, String contentHash, List<String> ignoredColumns, Status status,
                        UUID createdBy, Instant createdAt, Instant finishedAt, Totals totals) {
    /** After this, what the file brought is erased even if nobody decided. */
    public static final Duration REVIEW_TIME = Duration.ofDays(1);
    private static final int NAME_MAX = 120;

    public static ImportJob open(String fileName, String contentHash, List<String> ignoredColumns, UUID createdBy,
                                 Instant now) {
        final String given = fileName == null ? "" : fileName;
        final String clean = given.substring(Math.max(given.lastIndexOf('/'), given.lastIndexOf('\\')) + 1)
                .replaceAll("\\p{Cntrl}", "").strip();
        return new ImportJob(UUID.randomUUID(), clean.isEmpty() ? "archivo.xlsx"
                : clean.substring(0, Math.min(clean.length(), NAME_MAX)), contentHash,
                ignoredColumns.stream().map(each -> each.substring(0, Math.min(each.length(), NAME_MAX))).toList(),
                Status.PENDING, createdBy, now, null, null);
    }

    public ImportJob requirePending(Instant now) {
        if (status != Status.PENDING || !now.isBefore(createdAt.plus(REVIEW_TIME))) {
            throw PeopleException.importFinished();
        }
        return this;
    }

    public ImportJob finish(Status result, Totals counted, Instant now) {
        return new ImportJob(id, fileName, contentHash, ignoredColumns, result, createdBy, createdAt, now, counted);
    }

    public enum Status {
        PENDING,
        CONFIRMED,
        DISCARDED
    }

    public record Totals(int created, int updated, int skipped, int rejected) {
        public static Totals of(List<RowResult> results) {
            return new Totals(count(results, Outcome.CREATED), count(results, Outcome.UPDATED),
                    count(results, Outcome.SKIPPED), count(results, Outcome.REJECTED));
        }

        private static int count(List<RowResult> results, Outcome outcome) {
            return (int) results.stream().filter(result -> result.outcome() == outcome).count();
        }
    }

    public enum Outcome {
        CREATED,
        UPDATED,
        SKIPPED,
        REJECTED
    }

    /** @param recordId the record that was created or changed, or null */
    public record RowResult(int number, String sourceCode, Outcome outcome, UUID recordId, List<String> problems) {
    }
}

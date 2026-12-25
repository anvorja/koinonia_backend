package com.koinonia.people.model;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Compares the rows of a file with the records that exist now. It decides nothing that is doubtful. */
public record ImportReview(List<ReviewedRow> rows) {

    /** @param existing the records that may be of someone in the file */
    public static ImportReview of(List<ImportRow> rows, List<OfficialRecord> existing, UUID reviewer,
                                  LocalDate today) {
        final Map<String, OfficialRecord> byCode = new HashMap<>();
        existing.stream().filter(record -> record.sourceCode() != null)
                .forEach(record -> byCode.put(record.sourceCode(), record));
        final Set<String> repeated = repeatedCodes(rows);
        final List<ReviewedRow> reviewed = new ArrayList<>();
        for (final ImportRow row : rows) {
            if (!row.isUsable()) {
                reviewed.add(invalid(row));
            } else if (repeated.contains(row.sourceCode())) {
                reviewed.add(invalid(row.rejected("id_origen: está repetido en este archivo.")));
            } else if (byCode.containsKey(row.sourceCode())) {
                reviewed.add(known(row, byCode.get(row.sourceCode()), reviewer, today));
            } else {
                final List<Match> matches = matches(row, rows, existing);
                reviewed.add(new ReviewedRow(row, matches.isEmpty() ? Status.NEW : Status.POSSIBLE_DUPLICATE,
                        null, List.of(), matches));
            }
        }
        return new ImportReview(reviewed);
    }

    private static Set<String> repeatedCodes(List<ImportRow> rows) {
        final Set<String> seen = new HashSet<>();
        final Set<String> repeated = new HashSet<>();
        rows.stream().map(ImportRow::sourceCode).filter(code -> code != null && !seen.add(code))
                .forEach(repeated::add);
        return repeated;
    }

    private static ReviewedRow known(ImportRow row, OfficialRecord current, UUID reviewer, LocalDate today) {
        final RecordFacts next = current.facts().updatedWith(row.facts());
        final List<RecordFacts.Difference> differences = current.facts().differences(next);
        if (differences.isEmpty()) {
            return new ReviewedRow(row, Status.UNCHANGED, current, differences, List.of());
        }
        if (reviewer.equals(current.accountId())) {
            return invalid(row.rejected(PeopleException.ownRecord().getMessage()));
        }
        try {
            next.validate(today);
        } catch (PeopleException error) {
            return invalid(row.rejected(error.getMessage()));
        }
        return new ReviewedRow(row, Status.CHANGED, current, differences, List.of());
    }

    private static List<Match> matches(ImportRow row, List<ImportRow> rows, List<OfficialRecord> existing) {
        final List<Match> found = new ArrayList<>();
        existing.stream().filter(record -> Names.maybeSame(row.facts(), record.facts()))
                .forEach(record -> found.add(new Match(record.id(), record.facts().legalName(), null)));
        rows.stream().filter(other -> other != row && other.isUsable())
                .filter(other -> Names.maybeSame(row.facts(), other.facts()))
                .forEach(other -> found.add(new Match(null, other.label(), other.number())));
        return found;
    }

    private static ReviewedRow invalid(ImportRow row) {
        return new ReviewedRow(row, Status.INVALID, null, List.of(), List.of());
    }

    /** Changes when any answer of the review changes, so nobody confirms something different from what they saw. */
    public String fingerprint() {
        final StringBuilder all = new StringBuilder();
        for (final ReviewedRow each : rows) {
            all.append(each.row().number()).append(each.status())
                    .append(each.current() == null ? 0 : each.current().version())
                    .append(each.matches()).append(';');
        }
        return UUID.nameUUIDFromBytes(all.toString().getBytes(StandardCharsets.UTF_8)).toString();
    }

    public enum Status {
        NEW,
        UNCHANGED,
        CHANGED,
        POSSIBLE_DUPLICATE,
        INVALID
    }

    /** @param current the record that the row belongs to, when it already exists */
    public record ReviewedRow(ImportRow row, Status status, OfficialRecord current,
                              List<RecordFacts.Difference> differences, List<Match> matches) {

        /** Without an explicit approval, a doubtful row changes nothing. */
        public ImportJob.Outcome outcome(boolean approved) {
            return switch (status) {
                case NEW -> ImportJob.Outcome.CREATED;
                case UNCHANGED -> ImportJob.Outcome.SKIPPED;
                case CHANGED -> approved ? ImportJob.Outcome.UPDATED : ImportJob.Outcome.SKIPPED;
                case POSSIBLE_DUPLICATE -> approved ? ImportJob.Outcome.CREATED : ImportJob.Outcome.SKIPPED;
                case INVALID -> ImportJob.Outcome.REJECTED;
            };
        }
    }

    /** Someone who looks the same: a record, or another row of the file. */
    public record Match(UUID recordId, String name, Integer row) {
    }
}

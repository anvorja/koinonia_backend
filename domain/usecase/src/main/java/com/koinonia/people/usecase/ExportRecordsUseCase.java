package com.koinonia.people.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.people.model.Age;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.RecordExport;
import com.koinonia.people.model.gateways.ExportRepository;
import com.koinonia.people.model.gateways.OfficialRecordRepository;
import com.koinonia.people.model.gateways.PeopleSheetWriter;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Takes a list of adults out of the application, with a reason and leaving evidence. */
public class ExportRecordsUseCase {
    static final int SHOWN = 50;

    private final People people;
    private final Quotas quotas;
    private final Consents consents;
    private final OfficialRecordRepository records;
    private final ExportRepository exports;
    private final PeopleSheetWriter writer;
    private final Clock clock;

    public ExportRecordsUseCase(People people, Quotas quotas, Consents consents, OfficialRecordRepository records,
                                ExportRepository exports, PeopleSheetWriter writer, Clock clock) {
        this.people = people;
        this.quotas = quotas;
        this.consents = consents;
        this.records = records;
        this.exports = exports;
        this.writer = writer;
        this.clock = clock;
    }

    /** The evidence is stored before the file is handed over. */
    public byte[] export(String subject, String reason, Set<Membership> memberships, Set<RecordExport.Field> fields) {
        final Identity keeper = people.recordKeeper(subject);
        RecordExport.checkReason(reason);
        quotas.exportRecords(subject);
        final Instant now = clock.instant();
        final LocalDate today = LocalDate.now(clock);
        final List<OfficialRecord> found = records.findByMembership(memberships);
        final List<OfficialRecord> adults =
                found.stream().filter(each -> Age.isAdult(each.facts().birthDate(), today)).toList();
        final RecordExport export = RecordExport.of(reason, memberships, fields, adults,
                found.size() - adults.size(), keeper.id(), now);
        final byte[] file = writer.write(export.headers(),
                adults.stream().map(each -> export.row(each, mayWrite(each, export))).toList());
        exports.add(export);
        return file;
    }

    /** Who has no account gave the email to the church in person. */
    private boolean mayWrite(OfficialRecord person, RecordExport export) {
        return export.fields().contains(RecordExport.Field.EMAIL) && (person.accountId() == null
                || consents.given(person.accountId()).contains(Purpose.CHURCH_CONTACT));
    }

    public List<Done> latest(String subject) {
        people.recordKeeper(subject);
        final List<RecordExport> latest = exports.findLatest(SHOWN);
        final Map<UUID, Identity> keepers =
                people.findAll(latest.stream().map(RecordExport::exportedBy).distinct().toList()).stream()
                        .collect(Collectors.toMap(Identity::id, Function.identity()));
        return latest.stream().map(each -> new Done(each, keepers.get(each.exportedBy()))).toList();
    }

    /** @param by null when that account no longer exists */
    public record Done(RecordExport export, Identity by) {
    }
}

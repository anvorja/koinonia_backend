package com.koinonia.people.usecase;

import com.koinonia.access.CommunityVerifier;
import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.people.model.Age;
import com.koinonia.people.model.Declaration;
import com.koinonia.people.model.Names;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.PeopleException;
import com.koinonia.people.model.RecordChange;
import com.koinonia.people.model.RecordFacts;
import com.koinonia.people.model.gateways.DeclarationRepository;
import com.koinonia.people.model.gateways.OfficialRecordRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The office recognizes those who registered by themselves. What they declared becomes official only here. */
public class AnswerDeclarationsUseCase {
    static final int SHOWN = 100;
    static final int SUGGESTED = 10;

    private final People people;
    private final CommunityVerifier verifier;
    private final DeclarationRepository declarations;
    private final OfficialRecordRepository records;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public AnswerDeclarationsUseCase(People people, CommunityVerifier verifier, DeclarationRepository declarations,
                                     OfficialRecordRepository records, Notices notices, UnitOfWork unitOfWork,
                                     Clock clock) {
        this.people = people;
        this.verifier = verifier;
        this.declarations = declarations;
        this.records = records;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public List<Waiting> open(String subject) {
        people.recordKeeper(subject);
        final List<Declaration> open = declarations.findOpen(SHOWN);
        final Map<UUID, Identity> authors = people
                .findAll(open.stream().map(Declaration::accountId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Identity::id, Function.identity()));
        return open.stream().map(each -> new Waiting(each, authors.get(each.accountId()))).toList();
    }

    public Review review(String subject, UUID accountId) {
        final Identity keeper = people.recordKeeper(subject);
        final Declaration declaration = openOne(accountId);
        records.registerAccess(null, accountId, keeper.id(), clock.instant());
        final OfficialRecord own = records.findByAccount(accountId).orElse(null);
        // The account already has its record, so no other can be of the same person.
        final List<OfficialRecord> similar = own != null ? List.of(own)
                : records.findCandidates(List.of(), List.of(declaration.facts())).stream()
                        .filter(record -> Names.couldBe(record.facts(), declaration.facts())).limit(SUGGESTED)
                        .toList();
        return new Review(declaration, people.findAll(List.of(accountId)).getFirst(),
                verifier.wasWithdrawn(accountId), keeper.id().equals(accountId), similar);
    }

    /** The person already had a record. It stays as it is, and only gets the birth date if it had none. */
    public void join(String subject, UUID accountId, UUID recordId, String support, int version) {
        final Identity keeper = people.recordKeeper(subject);
        requireOther(keeper, accountId);
        unitOfWork.run(() -> {
            final LocalDate declared = accept(accountId, version).facts().birthDate();
            final OfficialRecord record = records.findById(recordId).orElseThrow(PeopleException::notFound);
            final Instant now = clock.instant();
            if (record.facts().birthDate() != null && !Age.isAdult(record.facts().birthDate(), dayOf(now))) {
                throw PeopleException.adultsOnly();
            }
            if (!records.save(new RecordChange(record.next(record.facts().withMissingBirthDate(declared)),
                    support, keeper.id(), now), record.version())) {
                throw PeopleException.recordChanged();
            }
            if (!accountId.equals(record.accountId()) && !records.link(recordId, accountId, now)) {
                throw PeopleException.alreadyLinked();
            }
            welcome(subject, accountId);
            return recordId;
        });
    }

    /**
     * The person is new for the office.
     *
     * @param facts what the office confirmed, not what the person declared
     * @param check how it was confirmed
     */
    public void register(String subject, UUID accountId, RecordFacts facts, Check check, int version) {
        final Identity keeper = people.recordKeeper(subject);
        requireOther(keeper, accountId);
        final Instant now = clock.instant();
        final RecordFacts valid = facts.validate(dayOf(now));
        if (!Age.isAdult(valid.birthDate(), dayOf(now))) {
            throw PeopleException.adultsOnly();
        }
        if (!check.anyway() && records.findCandidates(List.of(), List.of(valid)).stream()
                .anyMatch(record -> Names.maybeSame(record.facts(), valid))) {
            throw PeopleException.possibleDuplicate();
        }
        unitOfWork.run(() -> {
            accept(accountId, version).requireChecked(valid, check.confirmed());
            if (!records.save(new RecordChange(OfficialRecord.empty(accountId, null).next(valid),
                    check.support(), keeper.id(), now), 0)) {
                throw PeopleException.alreadyLinked();
            }
            welcome(subject, accountId);
            return valid;
        });
    }

    public void reject(String subject, UUID accountId, String reason, int version) {
        final Identity keeper = people.recordKeeper(subject);
        requireOther(keeper, accountId);
        unitOfWork.run(() -> {
            if (!declarations.reject(openOne(accountId).requireOpen(version).reject(reason), keeper.id())) {
                throw PeopleException.declarationChanged();
            }
            notices.send(NoticeKind.ACCOUNT_ANSWERED, List.of(accountId));
            return accountId;
        });
    }

    private void welcome(String subject, UUID accountId) {
        verifier.verify(subject, accountId);
        notices.send(NoticeKind.ACCOUNT_VERIFIED, List.of(accountId));
    }

    /** What was declared is no longer needed: the record and its history say what was confirmed, and by whom. */
    private Declaration accept(UUID accountId, int version) {
        final Declaration declaration = openOne(accountId).requireOpen(version);
        if (!declarations.accept(declaration)) {
            throw PeopleException.declarationChanged();
        }
        return declaration;
    }

    private Declaration openOne(UUID accountId) {
        return declarations.find(accountId).filter(each -> each.status() == Declaration.Status.OPEN)
                .orElseThrow(PeopleException::declarationChanged);
    }

    private static LocalDate dayOf(Instant when) {
        return LocalDate.ofInstant(when, ViewCommunityProfileUseCase.CHURCH_ZONE);
    }

    private static void requireOther(Identity keeper, UUID accountId) {
        if (keeper.id().equals(accountId)) {
            throw PeopleException.ownRecord();
        }
    }

    /**
     * @param support   the document or the person that confirmed it
     * @param confirmed the declared fields that were compared, one by one
     * @param anyway    the office already looked at the records that seem to be of the same person
     */
    public record Check(String support, Set<RecordFacts.Field> confirmed, boolean anyway) {
    }

    public record Waiting(Declaration declaration, Identity author) {
    }

    /** @param withdrawn someone of the office took the verification of this account away before */
    public record Review(Declaration declaration, Identity author, boolean withdrawn, boolean self,
                         List<OfficialRecord> similar) {
    }
}

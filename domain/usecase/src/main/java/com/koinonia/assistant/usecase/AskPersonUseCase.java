package com.koinonia.assistant.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.NeedsOffice;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.assistant.model.AssistantException;
import com.koinonia.assistant.model.Question;
import com.koinonia.assistant.model.Request;
import com.koinonia.assistant.model.gateways.RequestRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.PersonalDataHolder;
import com.koinonia.privacy.Purpose;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** What the assistant does not know, a person answers, and only when who asks wants it. */
public class AskPersonUseCase implements PersonalDataHolder {
    private static final int MAX_WAITING = 3;
    private static final int SHOWN = 100;
    private static final Duration KEPT = Duration.ofDays(90);

    private final People people;
    private final NeedsOffice office;
    private final Quotas quotas;
    private final Consents consents;
    private final RequestRepository requests;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public AskPersonUseCase(People people, NeedsOffice office, Quotas quotas, Consents consents,
                            RequestRepository requests, Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.office = office;
        this.quotas = quotas;
        this.consents = consents;
        this.requests = requests;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public List<Request> mine(String subject) {
        return requests.findByAccount(people.caller(subject).id());
    }

    public void send(String subject, String text) {
        final UUID caller = people.caller(subject).id();
        final Question question = new Question(text);
        quotas.askAssistant(subject);
        unitOfWork.run(() -> {
            if (!consents.givenUntilCommit(caller).contains(Purpose.PERSONAL_DATA)) {
                throw AssistantException.notReady("Para que te respondan, primero activa «Guardar mis datos» en "
                        + "Privacidad.");
            }
            if (requests.countWaiting(caller) >= MAX_WAITING) {
                throw AssistantException.notReady("Ya tienes " + MAX_WAITING + " preguntas por responder. Espera la "
                        + "respuesta o retira una.");
            }
            final Request request = Request.open(UUID.randomUUID(), caller, question, clock.instant());
            requests.add(request);
            final List<UUID> officers = office.officers().stream().map(Identity::id)
                    .filter(each -> !each.equals(caller)).toList();
            if (!officers.isEmpty()) {
                notices.send(NoticeKind.ASSISTANT_WAITING, officers);
            }
            return request;
        });
    }

    public void withdraw(String subject, UUID id) {
        if (!requests.withdraw(id, people.caller(subject).id())) {
            throw AssistantException.notFound();
        }
    }

    public Desk desk(String subject) {
        office.officer(subject);
        final List<Request> all = requests.findAll(SHOWN);
        return new Desk(all, people.findAll(all.stream().map(Request::accountId).distinct().toList()).stream()
                .collect(Collectors.toMap(Identity::id, Function.identity())));
    }

    public void answer(String subject, UUID id, String words, int version) {
        final UUID officer = office.officer(subject).id();
        unitOfWork.run(() -> {
            final Request next = requests.findForChange(id).orElseThrow(AssistantException::notFound)
                    .answer(words, officer, version, clock.instant());
            requests.update(next);
            notices.send(NoticeKind.ASSISTANT_ANSWERED, List.of(next.accountId()));
            return next;
        });
    }

    @Override
    public void erase(UUID accountId) {
        requests.deleteByAccount(accountId);
    }

    public int forgetOld() {
        return unitOfWork.run(() -> requests.deleteAnsweredBefore(clock.instant().minus(KEPT)));
    }

    public record Desk(List<Request> requests, Map<UUID, Identity> names) {
    }
}

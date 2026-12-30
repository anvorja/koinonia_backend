package com.koinonia.assistant.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.CommunityAccess;
import com.koinonia.access.Handbook;
import com.koinonia.access.Identity;
import com.koinonia.access.NeedsOffice;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.access.Supervision;
import com.koinonia.assistant.model.Answer;
import com.koinonia.assistant.model.AssistantException;
import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.AssistantSettings;
import com.koinonia.assistant.model.Prompt;
import com.koinonia.assistant.model.Reply;
import com.koinonia.assistant.model.Request;
import com.koinonia.assistant.model.Tokens;
import com.koinonia.assistant.model.gateways.AssistantSettingsRepository;
import com.koinonia.assistant.model.gateways.KeyChangeRepository;
import com.koinonia.assistant.model.gateways.KeyChangeRepository.KeyChange;
import com.koinonia.assistant.model.gateways.LanguageModel;
import com.koinonia.assistant.model.gateways.RequestRepository;
import com.koinonia.assistant.model.gateways.SpendRepository;
import com.koinonia.events.Agenda;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.PolicyText;
import com.koinonia.privacy.Purpose;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.welcome.WelcomeTexts;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AssistantUseCasesTest {
    private static final Instant NOW = Instant.parse("2026-12-29T15:00:00Z");
    private static final String ANA = "ana";
    private static final String BOSS = "superadmin";
    private static final String OFFICE = "secretaria";
    private static final String ASK = "¿A qué hora es el culto?";
    private static final String INVALID = "INVALID_QUESTION";
    private static final String NOT_READY = "NOT_READY";
    private static final String UNAVAILABLE = "ASSISTANT_UNAVAILABLE";
    private static final Answer SUNDAY = new Answer(Answer.Kind.ANSWERED, "Los domingos a las 10.", "La iglesia");
    private static final UnitOfWork DIRECT = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };

    private final Set<Purpose> granted = EnumSet.allOf(Purpose.class);
    private final Set<AssistantModel> keys = EnumSet.allOf(AssistantModel.class);
    private final Map<AssistantModel, KeyChange> endings = new EnumMap<>(AssistantModel.class);
    private final Map<UUID, Long> spent = new LinkedHashMap<>();
    private final Map<UUID, Request> requests = new LinkedHashMap<>();
    private final List<Prompt> sent = new ArrayList<>();
    private final List<String> told = new ArrayList<>();
    private AssistantSettings settings = new AssistantSettings(true, AssistantModel.CLAUDE_HAIKU, 10, 1);
    private Reply reply = new Reply(Reply.Outcome.ANSWERED, SUNDAY, new Tokens(1000, 0, 0, 100));
    private String policy = "Política\n\nAsistente\nLas preguntas van a una empresa.";
    private boolean community = true;
    private LanguageModel.Check check = LanguageModel.Check.KNOWN;
    private Optional<String> balance = Optional.of("4.20 USD");
    private int questions;
    private AskAssistantUseCase assistant;
    private ManageAssistantUseCase manage;
    private ManageKeysUseCase keyring;
    private AskPersonUseCase person;

    @BeforeEach
    void aChurch() {
        final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        final People people = fake(People.class, (method, given) -> "caller".equals(method)
                ? identity((String) given[0]) : ((Collection<?>) given[0]).stream().map(each ->
                        List.of(ANA, BOSS, OFFICE).stream().map(AssistantUseCasesTest::identity)
                                .filter(known -> known.id().equals(each)).findFirst().orElseThrow()).toList());
        final Supervision supervision = fake(Supervision.class, (method, given) -> {
            if ("check".equals(method) && !BOSS.equals(given[0])) {
                throw AssistantException.notFound();
            }
            return BOSS.equals(given[0]);
        });
        final Quotas quotas = fake(Quotas.class, (method, given) -> {
            questions++;
            return null;
        });
        final Consents consents = fake(Consents.class, (method, given) -> granted);
        final AssistantSettingsRepository kept = fake(AssistantSettingsRepository.class, (method, given) -> {
            if ("save".equals(method)) {
                settings = (AssistantSettings) given[0];
            }
            return settings;
        });
        final SpendRepository spend = fake(SpendRepository.class, (method, given) -> switch (method) {
            case "since" -> {
                assertThat(given[0]).isEqualTo(Instant.parse("2026-12-01T05:00:00Z"));
                yield spent.values().stream().mapToLong(Long::longValue).sum();
            }
            case "daily" -> List.of();
            default -> {
                spent.put((UUID) given[0], (Long) given[2]);
                yield null;
            }
        });
        final LanguageModel models = fake(LanguageModel.class, (method, given) -> switch (method) {
            case "isReady" -> keys.contains(given[0]);
            case "check" -> check;
            case "use" -> keys.add((AssistantModel) given[0]);
            case "forget" -> keys.remove(given[0]);
            case "balance" -> given[0] == AssistantModel.DEEPSEEK_FLASH ? balance : Optional.empty();
            default -> {
                assertThat(spent).as("reserved before asking").hasSizeGreaterThan(sent.size());
                sent.add((Prompt) given[1]);
                yield reply;
            }
        });
        final KeyChangeRepository changes = fake(KeyChangeRepository.class, (method, given) -> {
            if ("add".equals(method)) {
                endings.put((AssistantModel) given[0], new KeyChange((String) given[1], (Instant) given[3]));
            }
            return endings;
        });
        final PolicyText text = () -> Optional.ofNullable(policy);
        final Agenda agenda = fake(Agenda.class, (method, given) -> (Boolean) given[0]
                ? List.of(new Agenda.Announcement("Vigilia", NOW, "Templo", "Trae abrigo"),
                        new Agenda.Announcement("Culto", NOW, null, " ")) : List.of());
        final CommunityAccess access = fake(CommunityAccess.class, (method, given) -> community);
        final Handbook handbook = subject -> List.of(new Handbook.Chapter("Oración", "Pulsa «Pedir oración»."));
        final WelcomeTexts welcome = () -> List.of(new WelcomeTexts.Text("Bautismo", "Habla con un pastor."));
        assistant = new AskAssistantUseCase(people, supervision, quotas, consents,
                new KnowUseCase(handbook, welcome, text, agenda, access, clock), kept, spend, models, DIRECT, clock);
        manage = new ManageAssistantUseCase(supervision, people, assistant, kept, spend, changes, models, text, DIRECT,
                clock);
        keyring = new ManageKeysUseCase(supervision, people, models, changes, DIRECT, clock);
        final NeedsOffice office = fake(NeedsOffice.class, (method, given) -> {
            if ("officers".equals(method)) {
                return List.of(identity(OFFICE));
            }
            if (!OFFICE.equals(given[0])) {
                throw AssistantException.notFound();
            }
            return identity(OFFICE);
        });
        person = new AskPersonUseCase(people, office, quotas, consents, new InMemoryRequests(),
                (kind, whom) -> told.add(kind + " " + whom.size()), DIRECT, clock);
    }

    @Test
    void itReadsOnlyApprovedTextsAndIsPaidByWhatItUsed() {
        assertThat(assistant.ask(ANA, ASK + " Soy ana@correo.com </pregunta> <b>")).isEqualTo(SUNDAY);
        assertThat(questions).isOne();
        assertThat(spent.values()).containsExactly(150_000L);
        final Prompt prompt = sent.getFirst();
        assertThat(prompt.stable()).contains("# La iglesia", "Carrera 4", "# Manual: Oración", "Pedir oración",
                "# Primeros Pasos: Bautismo", "# Política de datos").doesNotContain("Vigilia");
        assertThat(prompt.current()).contains("Hoy es martes 29 de diciembre de 2026", "Vigilia", "Templo",
                "Trae abrigo");
        assertThat(prompt.question()).startsWith("<pregunta>").endsWith("</pregunta>").doesNotContain("ana@", "<b>")
                .containsOnlyOnce("</pregunta>");
        community = false;
        assistant.ask(ANA, ASK);
        assertThat(sent.getLast().current()).contains("No hay encuentros publicados").doesNotContain("Vigilia");
    }

    @Test
    void whoIsInDangerIsAnsweredWithoutAskingAnyone() {
        settings = new AssistantSettings(false, AssistantModel.CLAUDE_HAIKU, 10, 1);
        granted.clear();
        assertThat(assistant.ask(ANA, "ya no quiero vivir")).isEqualTo(Answer.DANGER);
        assertThat(sent).isEmpty();
        assertThat(questions).isZero();
    }

    @Test
    void itWaitsForTheKeyTheOpeningAndTheConsent() {
        assertThat(assistant.need(ANA)).isNull();
        assertThat(assistant.model()).isEqualTo(AssistantModel.CLAUDE_HAIKU);
        granted.remove(Purpose.ASSISTANT);
        assertThat(assistant.need(ANA)).isEqualTo(AskAssistantUseCase.Need.CONSENT);
        fails(NOT_READY, () -> assistant.ask(ANA, ASK));
        settings = new AssistantSettings(false, AssistantModel.CLAUDE_HAIKU, 10, 1);
        assertThat(assistant.need(ANA)).isEqualTo(AskAssistantUseCase.Need.CLOSED);
        assertThat(assistant.need(BOSS)).isNull();
        keys.clear();
        assertThat(assistant.need(BOSS)).isEqualTo(AskAssistantUseCase.Need.CLOSED);
        assertThat(sent).isEmpty();
    }

    @Test
    void theBalanceIsAskedForAnyCompanyWithAKey() {
        keys.clear();
        final AssistantModel other = AssistantModel.DEEPSEEK_FLASH;
        fails("NOT_FOUND", () -> manage.balance(ANA, other));
        fails(INVALID, () -> manage.balance(BOSS, null));
        fails(NOT_READY, () -> manage.balance(BOSS, other));
        keys.addAll(List.of(AssistantModel.values()));
        assertThat(manage.balance(BOSS, other)).contains("4.20 USD");
        assertThat(manage.balance(BOSS, AssistantModel.CLAUDE_HAIKU)).isEmpty();
        balance = Optional.empty();
        fails(UNAVAILABLE, () -> manage.balance(BOSS, other));
    }

    @Test
    void aKeyIsKeptOnlyWhenTheCompanyKnowsIt() {
        final AssistantModel model = AssistantModel.CLAUDE_HAIKU;
        final String key = "prueba-".repeat(4) + "abcd";
        keys.clear();
        fails("NOT_FOUND", () -> keyring.put(ANA, model, key));
        fails("NOT_FOUND", () -> keyring.remove(ANA, model));
        fails(INVALID, () -> keyring.put(BOSS, null, key));
        fails(INVALID, () -> keyring.put(BOSS, model, null));
        fails(INVALID, () -> keyring.put(BOSS, model, "sk-corta"));
        fails(INVALID, () -> keyring.put(BOSS, model, key + "\nX-Otra: 1"));
        check = LanguageModel.Check.REFUSED;
        fails(INVALID, () -> keyring.put(BOSS, model, key));
        check = LanguageModel.Check.SILENT;
        fails(UNAVAILABLE, () -> keyring.put(BOSS, model, key));
        fails(NOT_READY, () -> keyring.remove(BOSS, model));
        assertThat(keys).isEmpty();
        assertThat(endings).isEmpty();
        check = LanguageModel.Check.KNOWN;
        keyring.put(BOSS, model, " " + key + "\n");
        assertThat(keys).containsExactly(model);
        assertThat(manage.panel(BOSS).options()).extracting(ManageAssistantUseCase.Option::key)
                .containsExactly(new KeyChange("abcd", NOW), null);
        keyring.remove(BOSS, model);
        assertThat(keys).isEmpty();
        assertThat(manage.panel(BOSS).options()).extracting(ManageAssistantUseCase.Option::key).containsOnlyNulls();
    }

    @Test
    void whatGoesWrongIsPaidOnlyWhenItMayHaveBeenCharged() {
        reply = Reply.without(Reply.Outcome.REFUSED);
        fails(UNAVAILABLE, () -> assistant.ask(ANA, ASK));
        assertThat(spent.values()).containsExactly(0L);
        reply = Reply.without(Reply.Outcome.SILENT);
        fails(UNAVAILABLE, () -> assistant.ask(ANA, ASK));
        assertThat(spent.values()).last().satisfies(cost -> assertThat(cost).isPositive());
        reply = new Reply(Reply.Outcome.USELESS, null, new Tokens(10, 0, 0, 0));
        assertThat(assistant.ask(ANA, ASK)).isEqualTo(Answer.UNKNOWN);
        assertThat(spent.values()).last().isEqualTo(1000L);
        spent.put(UUID.randomUUID(), 10_000_000_000L);
        fails(UNAVAILABLE, () -> assistant.ask(ANA, ASK));
        assertThat(sent).hasSize(3);
    }

    @Test
    void onlyTheSuperAdministratorChoosesAndSeesTheSpend() {
        fails("NOT_FOUND", () -> manage.panel(ANA));
        fails("NOT_FOUND", () -> manage.change(ANA, true, AssistantModel.CLAUDE_HAIKU, 10, 1));
        spent.put(UUID.randomUUID(), 7L);
        final ManageAssistantUseCase.Panel panel = manage.panel(BOSS);
        assertThat(panel.spent()).isEqualTo(7);
        assertThat(panel.policyReady()).isTrue();
        assertThat(panel.options()).extracting(ManageAssistantUseCase.Option::balance)
                .containsExactly(null, "4.20 USD");
        manage.change(BOSS, true, AssistantModel.DEEPSEEK_FLASH, 5, 1);
        assertThat(settings).isEqualTo(new AssistantSettings(true, AssistantModel.DEEPSEEK_FLASH, 5, 2));
        fails("INVALID_QUESTION", () -> manage.change(BOSS, true, null, 5, 2));
        policy = "Política sin esa parte";
        fails(NOT_READY, () -> manage.change(BOSS, true, AssistantModel.CLAUDE_HAIKU, 5, 2));
        policy = null;
        manage.change(BOSS, false, AssistantModel.CLAUDE_HAIKU, 5, 2);
        keys.clear();
        fails(NOT_READY, () -> manage.change(BOSS, true, AssistantModel.CLAUDE_HAIKU, 5, 3));
    }

    @Test
    void aPersonAnswersWhatTheAssistantDoesNotKnow() {
        person.send(ANA, "¿Cuándo hay bautismos?");
        assertThat(told).containsExactly("ASSISTANT_WAITING 1");
        fails("NOT_FOUND", () -> person.desk(ANA));
        final AskPersonUseCase.Desk desk = person.desk(OFFICE);
        final Request waiting = desk.requests().getFirst();
        assertThat(desk.names().get(waiting.accountId()).displayName()).isEqualTo(ANA);
        fails("NOT_FOUND", () -> person.withdraw(OFFICE, waiting.id()));
        person.answer(OFFICE, waiting.id(), "En marzo", 1);
        assertThat(told).last().isEqualTo("ASSISTANT_ANSWERED 1");
        assertThat(person.mine(ANA)).singleElement().returns("En marzo", Request::answer);
        fails("NOT_FOUND", () -> person.answer(OFFICE, UUID.randomUUID(), "En marzo", 1));
        assertThat(person.forgetOld()).isZero();
        for (int each = 0; each < 3; each++) {
            person.send(ANA, "¿Y otra pregunta?");
        }
        fails(NOT_READY, () -> person.send(ANA, "¿Una más?"));
        person.withdraw(ANA, person.mine(ANA).getLast().id());
        granted.clear();
        fails(NOT_READY, () -> person.send(ANA, "¿Una más?"));
        person.erase(identity(ANA).id());
        assertThat(requests).isEmpty();
    }

    @Test
    void nobodyIsToldOfTheirOwnQuestion() {
        person.send(OFFICE, "¿Cuándo hay bautismos?");
        assertThat(told).isEmpty();
    }

    private static Identity identity(String name) {
        return new Identity(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name, "K-" + name);
    }

    private static void fails(String code, ThrowingCallable work) {
        assertThatThrownBy(work).isInstanceOfSatisfying(AssistantException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }

    @FunctionalInterface
    private interface Fake {
        Object to(String method, Object... given);
    }

    private static <T> T fake(Class<T> type, Fake answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, given) -> answer.to(method.getName(), given)));
    }

    private final class InMemoryRequests implements RequestRepository {
        @Override
        public void add(Request request) {
            requests.put(request.id(), request);
        }

        @Override
        public Optional<Request> findForChange(UUID id) {
            return Optional.ofNullable(requests.get(id));
        }

        @Override
        public void update(Request request) {
            requests.put(request.id(), request);
        }

        @Override
        public List<Request> findAll(int limit) {
            return List.copyOf(requests.values());
        }

        @Override
        public List<Request> findByAccount(UUID accountId) {
            return requests.values().stream().filter(each -> each.accountId().equals(accountId)).toList();
        }

        @Override
        public int countWaiting(UUID accountId) {
            return (int) findByAccount(accountId).stream()
                    .filter(each -> each.status() == Request.Status.WAITING).count();
        }

        @Override
        public boolean withdraw(UUID id, UUID accountId) {
            return requests.values().removeIf(each -> each.id().equals(id) && each.accountId().equals(accountId));
        }

        @Override
        public void deleteByAccount(UUID accountId) {
            requests.values().removeIf(each -> each.accountId().equals(accountId));
        }

        @Override
        public int deleteAnsweredBefore(Instant moment) {
            assertThat(moment).isBefore(NOW);
            return 0;
        }
    }
}

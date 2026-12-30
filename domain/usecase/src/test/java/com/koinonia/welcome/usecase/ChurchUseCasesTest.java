package com.koinonia.welcome.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.koinonia.access.Identity;
import com.koinonia.access.Publishers;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.welcome.ChurchFacts;
import com.koinonia.welcome.model.ChurchPage;
import com.koinonia.welcome.model.ChurchText;
import com.koinonia.welcome.model.ChurchTopic;
import com.koinonia.welcome.model.OfficeClosure;
import com.koinonia.welcome.model.OfficeHour;
import com.koinonia.welcome.model.OfficeWeek;
import com.koinonia.welcome.model.WelcomeException;
import com.koinonia.welcome.model.gateways.ChurchPageRepository;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChurchUseCasesTest {
    /** Still the 6th in Cali. */
    private static final Instant NOW = Instant.parse("2027-01-07T03:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2027, 1, 6);
    private static final Identity XIMENA = new Identity(UUID.randomUUID(), "Ximena", "00000011");
    private static final String OFFICE = "ximena";
    private final Publishers publishers = mock(Publishers.class);
    private final Church church = new Church();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final ReadChurchUseCase read = new ReadChurchUseCase(church, clock);
    private final ManageChurchUseCase manage = new ManageChurchUseCase(publishers, church, new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }, clock);

    @BeforeEach
    void theOffice() {
        when(publishers.churchEditor(OFFICE)).thenReturn(XIMENA);
    }

    @Test
    void whatIsNotWrittenIsSaidSo() {
        assertThat(read.today()).extracting(ChurchFacts.Fact::title).containsExactly("Misión y visión",
                "Historia de la iglesia", "Años de la iglesia", "Ministerios de la iglesia",
                "Transmisión del culto", "Horario de la secretaría");
        assertThat(fact("Historia de la iglesia")).contains("no tengo escrita");
        assertThat(fact("Misión y visión")).contains("no tengo escritas");
        assertThat(fact("Transmisión del culto")).contains("Las prédicas transmitidas", "devocionales");
        assertThat(fact("Años de la iglesia")).contains("no tengo escrito");
        assertThat(fact("Horario de la secretaría")).contains("todavía no ha publicado");
    }

    @Test
    void whatTheOfficeWritesIsReadAtOnce() {
        manage.write(OFFICE, ChurchTopic.MISSION, "Servir", 0);
        manage.write(OFFICE, ChurchTopic.LIVE, "En YouTube", 0);
        manage.write(OFFICE, ChurchTopic.HISTORY, "Predica en la ciudad desde 1948.", 0);
        assertThat(fact("Años de la iglesia")).isEqualTo("La iglesia existe desde 1948: en 2027 cumple 79 años.");
        manage.setWeek(OFFICE, new OfficeWeek(List.of(
                new OfficeHour(DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.NOON))));
        final UUID id = manage.addClosure(OFFICE, closure(null, TODAY, TODAY.plusDays(4), "Vacaciones"));
        assertThat(fact("Misión y visión")).isEqualTo("Misión: Servir");
        assertThat(fact("Transmisión del culto")).isEqualTo("En YouTube");
        assertThat(fact("Horario de la secretaría")).startsWith("La secretaría no atiende del 6 al 10 de enero de "
                + "2027. Motivo: Vacaciones.\nHorario normal").contains("Lunes: 8:00 a. m. a 12:00 p. m.");
        assertThat(read.read().closed()).isTrue();

        manage.changeClosure(OFFICE, closure(id, TODAY.plusDays(1), TODAY.plusDays(1), ""));
        assertThat(read.read().closed()).isFalse();
        assertThat(fact("Horario de la secretaría")).startsWith("La secretaría no atiende el jueves 7 de enero")
                .doesNotContain("Motivo");
        manage.removeClosure(OFFICE, id);
        assertThat(manage.read(OFFICE).closures()).isEmpty();
        assertThat(church.history).containsExactly("MISSION", "LIVE", "HISTORY", "OFFICE_HOURS", "CLOSURE", "CLOSURE",
                "CLOSURE_REMOVED");
    }

    @Test
    void nobodyWritesOverWhatTheyDidNotRead() {
        manage.write(OFFICE, ChurchTopic.HISTORY, "Desde 1948", 0);
        assertThatThrownBy(() -> manage.write(OFFICE, ChurchTopic.HISTORY, "Otra", 0))
                .isInstanceOf(WelcomeException.class).hasMessageContaining("Otra persona");
        church.busy = true;
        assertThatThrownBy(() -> manage.write(OFFICE, ChurchTopic.HISTORY, "Otra", 1))
                .isInstanceOf(WelcomeException.class);
        assertThat(church.history).hasSize(1);
    }

    @Test
    void closuresHaveALimitAndTheOnesThatAreGoneCannotChange() {
        final OfficeClosure gone = closure(UUID.randomUUID(), TODAY, TODAY, "");
        assertThatThrownBy(() -> manage.changeClosure(OFFICE, gone)).hasMessageContaining("ya no está");
        assertThatThrownBy(() -> manage.removeClosure(OFFICE, gone.id())).hasMessageContaining("ya no está");
        for (int each = 0; each < ManageChurchUseCase.MOST_CLOSURES; each++) {
            manage.addClosure(OFFICE, gone);
        }
        assertThatThrownBy(() -> manage.addClosure(OFFICE, gone)).hasMessageContaining("máximo 20");
    }

    private String fact(String title) {
        return read.today().stream().filter(each -> each.title().equals(title)).findFirst().orElseThrow().text();
    }

    private static OfficeClosure closure(UUID id, LocalDate from, LocalDate to, String reason) {
        return new OfficeClosure(id, from, to, reason);
    }

    private static final class Church implements ChurchPageRepository {
        private final Map<ChurchTopic, ChurchText> texts = new EnumMap<>(ChurchTopic.class);
        private final List<OfficeClosure> closures = new ArrayList<>();
        private final List<String> history = new ArrayList<>();
        private OfficeWeek week = new OfficeWeek(List.of());
        private boolean busy;

        @Override
        public ChurchPage find(LocalDate today) {
            return new ChurchPage(Arrays.stream(ChurchTopic.values())
                    .map(each -> texts.getOrDefault(each, ChurchText.none(each))).toList(), week, closures);
        }

        @Override
        public boolean save(ChurchText text, UUID by) {
            if (!busy) {
                texts.put(text.topic(), text);
            }
            return !busy;
        }

        @Override
        public void save(OfficeWeek changed) {
            week = changed;
        }

        @Override
        public void save(OfficeClosure closure) {
            deleteClosure(closure.id());
            closures.add(closure);
        }

        @Override
        public boolean deleteClosure(UUID id) {
            return closures.removeIf(each -> each.id().equals(id));
        }

        @Override
        public void keepHistory(String what, String detail, UUID by, Instant when) {
            history.add(what);
        }
    }
}

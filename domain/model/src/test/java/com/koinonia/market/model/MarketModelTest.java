package com.koinonia.market.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class MarketModelTest {
    private static final Instant NOW = Instant.parse("2026-12-29T15:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    private static final UUID OWNER = UUID.randomUUID();
    private static final String REASON = "Falta el barrio";
    private static final AdDetails BUSINESS = AdDetails.business(" Tortas de Ana ", "Tortas por encargo",
            "San Fernando", true, " ");
    private static final AdDetails JOB = AdDetails.job("Auxiliar de bodega", "Recibir y ordenar", "Centro",
            "Ferretería Luz", "Lunes a viernes", Contract.FIXED_TERM, "Salario mínimo");

    @Test
    void anAdIsTidyAndComplete() {
        final Ad ad = Ad.propose(OWNER, BUSINESS, NOW);
        assertThat(ad.details().title()).isEqualTo("Tortas de Ana");
        assertThat(ad.details().contact()).isNull();
        assertThat(ad.isShown(TODAY)).isFalse();
        invalid(() -> propose(AdDetails.business("Tortas", "Tortas por encargo", "Centro", null, null)));
        invalid(() -> propose(AdDetails.business("T", "Tortas por encargo", "Centro", true, null)));
        invalid(() -> propose(AdDetails.business(null, "Tortas por encargo", "Centro", true, null)));
        invalid(() -> propose(AdDetails.business("Tortas", "Tortas por encargo", "Centro", true, "ab")));
        invalid(() -> propose(AdDetails.job("Auxiliar", "Recibir y ordenar", "Centro", "Luz SAS", "Todo el día", null,
                "Mínimo")));
        invalid(() -> propose(AdDetails.job("Auxiliar", "Recibir y ordenar", "Centro", "Luz SAS", "Todo el día",
                Contract.TASK, "")));
        invalid(() -> propose(new AdDetails(null, "Auxiliar", "Recibir y ordenar", "Centro", null, null, null, null,
                null, null)));
        invalid(() -> propose(new AdDetails(AdDetails.Kind.BUSINESS, "Tortas", "Tortas por encargo", "Centro", true,
                null, "Luz SAS", null, null, null)));
    }

    @Test
    void aJobLastsThirtyDaysAndDoesNotChange() {
        final Ad job = Ad.propose(OWNER, JOB, NOW).publish(1, TODAY);
        assertThat(job.lastDay()).isEqualTo("2027-01-28");
        assertThat(job.isShown(job.lastDay())).isTrue();
        assertThat(job.isShown(job.lastDay().plusDays(1))).isFalse();
        assertThat(job.mayConfirm(job.lastDay())).isFalse();
        changed(() -> job.edit(JOB, 2));
        changed(() -> job.confirm(2, TODAY));
        changed(() -> job.publish(2, TODAY));
        changed(() -> job.reject(REASON, 2));
        assertThat(job.withdraw(REASON, 2, NOW)).returns(REASON, Ad::answer).returns(Ad.Status.CLOSED, Ad::status);
        final Ad closed = job.close(2, NOW);
        assertThat(closed.closedAt()).isEqualTo(NOW);
        changed(() -> closed.close(3, NOW));
        changed(() -> closed.edit(JOB, 3));
        changed(() -> closed.withdraw(REASON, 3, NOW));
    }

    @Test
    void aBusinessIsConfirmedEverySixMonths() {
        final Ad business = Ad.propose(OWNER, BUSINESS, NOW).publish(1, TODAY);
        assertThat(business.lastDay()).isEqualTo("2027-06-29");
        changed(() -> business.confirm(2, TODAY));
        final LocalDate later = LocalDate.of(2027, 7, 2);
        assertThat(business.confirm(2, later).lastDay()).isEqualTo("2028-01-02");
        final Ad edited = business.edit(BUSINESS, 2);
        assertThat(edited).returns(Ad.Status.WAITING, Ad::status).returns(null, Ad::lastDay);
        final Ad rejected = edited.reject(REASON, 3);
        assertThat(rejected.answer()).isEqualTo(REASON);
        assertThat(rejected.edit(BUSINESS, 4).answer()).isNull();
        invalid(() -> rejected.edit(JOB, 4));
        invalid(() -> edited.reject("No", 3));
        changed(() -> edited.close(9, NOW));
    }

    @Test
    void whoIsNotChosenStopsSharingThePhone() {
        final Application sent = Application.send(UUID.randomUUID(), OWNER, "Tengo dos años de experiencia", true, NOW);
        assertThat(sent.toString()).doesNotContain("experiencia");
        final Application chosen = sent.answer(true, "Te llamo mañana");
        assertThat(chosen).returns(true, Application::phone).returns("Te llamo mañana", Application::reply);
        changed(() -> chosen.answer(true, null));
        final Application declined = chosen.answer(false, " ");
        assertThat(declined).returns(false, Application::phone).returns(null, Application::reply);
        changed(() -> declined.answer(true, null));
        invalid(() -> Application.send(UUID.randomUUID(), OWNER, "Hola", false, NOW));
    }

    private static void propose(AdDetails details) {
        Ad.propose(OWNER, details, NOW);
    }

    private static void invalid(ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOf(MarketException.class).hasFieldOrPropertyWithValue("code",
                "INVALID_MARKET");
    }

    private static void changed(ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOf(MarketException.class).hasFieldOrPropertyWithValue("code",
                "MARKET_CHANGED");
    }
}

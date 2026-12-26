package com.koinonia.talents.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.shared.DomainException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TalentTest {
    private static final UUID ANA = UUID.randomUUID();

    @Test
    void whatSomeoneWritesIsOnlyADeclaration() {
        final Talent talent = Talent.write(ANA, draft(TalentKind.PROFESSION, "  Contadora ", null));
        assertThat(talent.title()).isEqualTo("Contadora");
        assertThat(talent.description()).isNull();
        assertThat(talent.terms()).isEqualTo(Terms.NOT_OFFERED);
        assertThat(talent.review()).isEqualTo(ReviewStatus.NONE);
        rejected("INVALID_TALENT", () -> Talent.write(ANA, draft(TalentKind.TALENT, "ab", null)));
        rejected("INVALID_TALENT", () -> Talent.write(ANA, draft(TalentKind.TALENT, null, null)));
        rejected("INVALID_TALENT", () -> Talent.write(ANA, draft(null, "Guitarra", null)));
        rejected("INVALID_TALENT", () -> Talent.write(ANA, draft(TalentKind.TALENT, "Guitarra", "x".repeat(301))));
        rejected("INVALID_TALENT", () -> Talent.write(ANA,
                new Talent.Draft(TalentKind.TALENT, null, "Guitarra", null, null)));
    }

    @Test
    void theChurchConfirmsOnlyProfessionsAndTradesThatSomeoneAskedFor() {
        final Talent talent = Talent.write(ANA, draft(TalentKind.TRADE, "Electricista", null));
        rejected("TALENT_CHANGED", () -> talent.answer(true, "Tarjeta"));
        final Talent asked = talent.askReview();
        rejected("TALENT_CHANGED", asked::askReview);
        assertThat(asked.answer(true, "Vi la tarjeta").answer()).isNull();
        final Talent no = asked.answer(false, "El documento está vencido");
        assertThat(no.answer()).isEqualTo("El documento está vencido");
        assertThat(no.askReview().review()).isEqualTo(ReviewStatus.ASKED);
        assertThat(no.askReview().answer()).isNull();
        rejected("INVALID_TALENT", () -> Talent.write(ANA, draft(TalentKind.TALENT, "Guitarra", null)).askReview());
        rejected("INVALID_TALENT", () -> Talent.note("  si "));
    }

    @Test
    void anotherTextIsNoLongerConfirmed() {
        final Talent asked = Talent.write(ANA, draft(TalentKind.TRADE, "Electricista", null)).askReview();
        final Talent verified = asked.answer(true, "Vi la tarjeta");
        assertThat(verified.edit(new Talent.Draft(TalentKind.TRADE, TalentCategory.HOME_REPAIR, "Electricista", null,
                Terms.PAID)).review()).isEqualTo(ReviewStatus.VERIFIED);
        assertThat(verified.edit(draft(TalentKind.TRADE, "Electricista de alta tensión", null)).review())
                .isEqualTo(ReviewStatus.NONE);
        assertThat(verified.edit(draft(TalentKind.TRADE, "Electricista", "Alta tensión")).review())
                .isEqualTo(ReviewStatus.NONE);
        assertThat(asked.edit(draft(TalentKind.TRADE, "Plomero", null)).review()).isEqualTo(ReviewStatus.ASKED);
        assertThat(asked.edit(draft(TalentKind.INTEREST, "Plomero", null)).review()).isEqualTo(ReviewStatus.NONE);
    }

    private static Talent.Draft draft(TalentKind kind, String title, String description) {
        return new Talent.Draft(kind, TalentCategory.HOME_REPAIR, title, description, null);
    }

    private static void rejected(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(DomainException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }
}

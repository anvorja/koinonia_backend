package com.koinonia.sharing.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.sharing.model.Category;
import com.koinonia.sharing.model.Kit;
import com.koinonia.sharing.model.Measure;
import com.koinonia.sharing.model.Supply;
import com.koinonia.sharing.model.Wanted;
import com.koinonia.sharing.usecase.KeepStoreUseCase.Wish;
import com.koinonia.sharing.usecase.ManageKitsUseCase.Counted;
import com.koinonia.sharing.usecase.ManageKitsUseCase.Draft;
import com.koinonia.sharing.usecase.ManageStoreUseCase.Arrival;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class KitUseCasesTest extends SharingFixture {
    private static final String KEEPER = "keeper";
    private static final String NURSE = "nurse";
    private static final LocalDate LATER = TODAY.plusDays(200);
    private static final Supply TUNA = Supply.of(Category.FOOD, "Atún en agua", null, Measure.CAN);
    private static final Supply SOAP = Supply.of(Category.HYGIENE, "Jabón", null, Measure.UNIT);
    private static final Draft BAG = new Draft("Mercado básico", 5, List.of(Kit.Part.of(TUNA, 3),
            Kit.Part.of(SOAP, 1)));

    @Test
    void itSaysForHowManyFamiliesThereIsEnoughAndWhatIsMissing() {
        kits.create(OFFICE, BAG);
        assertThat(only().stock().complete()).isZero();
        receive(Supply.of(Category.FOOD, "ATUN  en agua", null, Measure.CAN), 4, LATER);
        receive(TUNA, 4, TODAY.plusDays(3));
        receive(SOAP, 9, null);
        receive(Supply.of(Category.FOOD, "Atún en agua", null, Measure.BOX), 50, LATER);
        final Kit.Stock stock = only().stock();
        assertThat(stock.complete()).isEqualTo(2);
        assertThat(stock.parts()).extracting(Kit.Have::quantity).containsExactly(8, 9);
        assertThat(stock.parts()).extracting(Kit.Have::missing).containsExactly(7, 0);
        assertThat(kits.kits(KEEPER)).hasSize(1);
        assertThat(kits.kits(NURSE)).isEmpty();
        rejected("NOT_ALLOWED", () -> kits.kits("ana"));
    }

    @Test
    void whatExpiresFirstGoesFirstAndNothingLeavesUntilTheDelivery() {
        kits.create(OFFICE, BAG);
        final UUID id = only().kit().id();
        receive(TUNA, 4, LATER);
        receive(TUNA, 4, TODAY.plusDays(3));
        receive(SOAP, 9, null);
        final List<Kit.Taken> taken = kits.pick(KEEPER, id, 2);
        assertThat(taken).extracting(Kit.Taken::quantity).containsExactly(4, 2, 2);
        assertThat(supplies.lots.get(taken.getFirst().lotId()).expiresOn()).isEqualTo(TODAY.plusDays(3));
        assertThat(only().stock().complete()).isEqualTo(2);
        deliver.within(KEEPER, "Jornada", taken.stream().map(each -> new Wish(each.lotId(), each.quantity()))
                .toList());
        assertThat(only().stock().complete()).isZero();
        rejected("NOT_READY", () -> kits.pick(KEEPER, id, 1));
        receive(TUNA, 1, LATER);
        rejected("NOT_READY", () -> kits.pick(KEEPER, id, 2));
        rejected(INVALID, () -> kits.pick(KEEPER, id, 0));
        rejected("NOT_ALLOWED", () -> kits.pick(NURSE, id, 1));
        rejected(NOT_FOUND, () -> kits.pick(KEEPER, UUID.randomUUID(), 1));
    }

    @Test
    void whatIsMissingIsAskedForWithoutSayingHowMuch() {
        kits.create(OFFICE, BAG);
        final UUID id = only().kit().id();
        manage.want(OFFICE, Category.FOOD, Wanted.Level.URGENT, null);
        manage.want(OFFICE, Category.HYGIENE, Wanted.Level.ENOUGH, "Ya hay");
        rejected("ONLY_COMMUNITY", () -> kits.ask(KEEPER, id));
        kits.ask(OFFICE, id);
        assertThat(bring.wanted()).extracting(Wanted::level)
                .containsExactly(Wanted.Level.URGENT, Wanted.Level.NEEDED);
        assertThat(bring.wanted()).extracting(Wanted::note)
                .containsExactly("Sobre todo: Atún en agua", "Sobre todo: Jabón");
        receive(TUNA, 15, LATER);
        receive(SOAP, 5, null);
        rejected("NOT_READY", () -> kits.ask(OFFICE, id));
        // A long list never goes beyond what a note may have.
        kits.create(OFFICE, new Draft("Otro", 1, IntStream.range(0, 9).mapToObj(each -> Kit.Part.of(
                Supply.of(Category.OTHER, "x".repeat(40) + each, null, Measure.UNIT), 1)).toList()));
        kits.ask(OFFICE, kits.kits(OFFICE).getLast().kit().id());
        assertThat(bring.wanted().getLast().note()).hasSizeLessThanOrEqualTo(160).contains("0, ", "2");
    }

    @Test
    void onlyTheOfficeWritesThem() {
        rejected("ONLY_COMMUNITY", () -> kits.create(KEEPER, BAG));
        kits.create(PASTOR, BAG);
        final Kit kit = only().kit();
        rejected("ONLY_COMMUNITY", () -> kits.change(KEEPER, kit.id(), BAG, 1));
        kits.change(OFFICE, kit.id(), new Draft("Mercado grande", 9, List.of(Kit.Part.of(SOAP, 2))), 1);
        assertThat(only().kit().name()).isEqualTo("Mercado grande");
        rejected(CHANGED, () -> kits.change(OFFICE, kit.id(), BAG, 1));
        rejected(NOT_FOUND, () -> kits.change(OFFICE, UUID.randomUUID(), BAG, 1));
        rejected("ONLY_COMMUNITY", () -> kits.delete(KEEPER, kit.id()));
        kits.delete(OFFICE, kit.id());
        assertThat(kits.kits(OFFICE)).isEmpty();
        for (int each = 0; each < ManageKitsUseCase.MAX_KITS; each++) {
            kits.create(OFFICE, BAG);
        }
        rejected("TOO_MANY", () -> kits.create(OFFICE, BAG));
    }

    private Counted only() {
        assertThat(kits.kits(OFFICE)).hasSize(1);
        return kits.kits(OFFICE).getFirst();
    }

    private void receive(Supply supply, int quantity, LocalDate expiresOn) {
        manage.receive(OFFICE, new Arrival(supply, quantity, expiresOn, false, false));
    }
}

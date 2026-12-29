package com.koinonia.volunteers.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.volunteers.model.Clearance;
import com.koinonia.volunteers.model.Risk;
import com.koinonia.volunteers.model.gateways.ClearanceRepository;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FindRespondersUseCaseTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);

    private final Clearance good = given(Risk.RESCUE, TODAY);
    private final Clearance late = given(Risk.RESCUE, TODAY.minusDays(1));
    private final Clearance leader = given(Risk.EMERGENCY, TODAY.plusDays(30));
    private final List<Clearance> all = List.of(good, late, leader);
    private final FindRespondersUseCase responders = new FindRespondersUseCase(
            (ClearanceRepository) Proxy.newProxyInstance(ClearanceRepository.class.getClassLoader(),
                    new Class<?>[] {ClearanceRepository.class}, (self, method, given) -> switch (method.getName()) {
                        case "findAll" -> all;
                        case "findByAccount" -> of(given[0]);
                        case "findUntilCommit" -> of(given[0]).stream()
                                .filter(each -> each.risk() == given[1]).findFirst();
                        default -> throw new UnsupportedOperationException(method.getName());
                    }));

    @Test
    void leadingAndGoingAreDifferentAndBothEnd() {
        assertThat(responders.leaders(TODAY)).containsExactly(leader.accountId());
        assertThat(responders.helpers(TODAY)).containsExactly(good.accountId());
        assertThat(responders.mayHelpUntilCommit(good.accountId(), TODAY)).isTrue();
        for (final Clearance other : List.of(late, leader)) {
            assertThat(responders.mayHelpUntilCommit(other.accountId(), TODAY)).isFalse();
        }
    }

    private List<Clearance> of(Object accountId) {
        return all.stream().filter(each -> each.accountId().equals(accountId)).toList();
    }

    private static Clearance given(Risk risk, LocalDate until) {
        return new Clearance(UUID.randomUUID(), risk, "Entrevista hecha", until, UUID.randomUUID(), Instant.EPOCH);
    }
}

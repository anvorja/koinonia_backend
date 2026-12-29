package com.koinonia.volunteers.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.volunteers.model.Clearance;
import com.koinonia.volunteers.model.Risk;
import com.koinonia.volunteers.model.gateways.ClearanceRepository;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CheckTeachersUseCaseTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    private static final UUID LEO = UUID.randomUUID();

    @Test
    void onlyWhoAPastorLetsBeWithMinorsAndWhileItLasts() {
        assertThat(may(Risk.MINORS, TODAY)).containsOnly(true);
        assertThat(may(Risk.MINORS, TODAY.minusDays(1))).containsOnly(false);
        assertThat(may(Risk.DRIVING, TODAY)).containsOnly(false);
    }

    private static List<Boolean> may(Risk risk, LocalDate until) {
        final Clearance clearance = new Clearance(LEO, risk, "Entrevista y curso", until, UUID.randomUUID(),
                Instant.EPOCH);
        final ClearanceRepository stored = (ClearanceRepository) Proxy.newProxyInstance(
                ClearanceRepository.class.getClassLoader(), new Class<?>[] {ClearanceRepository.class},
                (self, method, given) -> "findByAccount".equals(method.getName()) ? List.of(clearance)
                        : Optional.of(clearance));
        final CheckTeachersUseCase teachers = new CheckTeachersUseCase(stored);
        return List.of(teachers.mayTeachMinors(LEO, TODAY), teachers.mayTeachMinorsUntilCommit(LEO, TODAY));
    }
}

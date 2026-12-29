package com.koinonia.access.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Pastors;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.AttemptLimit;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.VerificationStatus;
import com.koinonia.shared.DomainException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProtectPeopleUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");

    private final InMemoryRoles roles = new InMemoryRoles();
    private final InMemoryAccounts accounts = new InMemoryAccounts(roles);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final ProtectPeopleUseCase protection = new ProtectPeopleUseCase(accounts,
            new ResolveAccountUseCase(accounts),
            new ResolveRolesUseCase(roles, () -> Set.of("boss"), () -> true, clock),
            new LimitAttemptsUseCase(new InMemoryAttempts(), action -> new AttemptLimit(2, Duration.ofDays(1)),
                    clock), () -> Set.of("boss"), clock);

    @Test
    void onlyTheTeamAttendsReports() {
        final Account carer = store("carer", AccountStatus.ACTIVE);
        final Account pastor = store("pastor", AccountStatus.ACTIVE);
        store("boss", AccountStatus.ACTIVE);
        give(carer, Role.CARE_TEAM);
        give(pastor, Role.PASTOR);
        give(store("secretary", AccountStatus.ACTIVE), Role.SECRETARY);
        assertThat(protection.protectors()).extracting(each -> each.identity().id())
                .contains(carer.id(), pastor.id()).hasSize(3);
        assertThat(protection.protector("carer")).satisfies(each -> {
            assertThat(each.identity().id()).isEqualTo(carer.id());
            assertThat(each.careTeam()).isTrue();
            assertThat(each.pastor()).isFalse();
        });
        assertThat(protection.protector("pastor").pastor()).isTrue();
        assertThat(protection.protector("boss").pastor()).isFalse();
        assertThatThrownBy(() -> protection.protector("secretary")).isInstanceOf(DomainException.class);
    }

    @Test
    void theAdministratorReviewsPrayersButNotThePrivateOnes() {
        final Account pastor = store("pastor", AccountStatus.ACTIVE);
        final Account boss = store("boss", AccountStatus.ACTIVE);
        give(pastor, Role.PASTOR);
        give(store("carer", AccountStatus.ACTIVE), Role.CARE_TEAM);
        assertThat(protection.all()).containsExactlyInAnyOrder(new Pastors.Pastor(pastor.id(), true),
                new Pastors.Pastor(boss.id(), false));
        assertThat(protection.pastor("pastor").readsPrivate()).isTrue();
        assertThat(protection.pastor("boss").readsPrivate()).isFalse();
        assertThatThrownBy(() -> protection.pastor("carer")).isInstanceOf(DomainException.class);
    }

    @Test
    void onlyWhoRunsThePlatformSupervises() {
        store("boss", AccountStatus.ACTIVE);
        give(store("pastor", AccountStatus.ACTIVE), Role.PASTOR);
        assertThatCode(() -> protection.check("boss")).doesNotThrowAnyException();
        assertThatThrownBy(() -> protection.check("pastor")).isInstanceOf(DomainException.class);
    }

    @Test
    void thoseWhoVerifyAreToldAndAskingHasALimit() {
        final Account pastor = store("pastor", AccountStatus.ACTIVE);
        final Account secretary = store("secretary", AccountStatus.ACTIVE);
        final Account boss = store("boss", AccountStatus.ACTIVE);
        give(pastor, Role.PASTOR);
        give(secretary, Role.SECRETARY);
        give(store("carer", AccountStatus.ACTIVE), Role.CARE_TEAM);
        assertThat(protection.attendants()).containsExactlyInAnyOrder(pastor.id(), secretary.id(), boss.id());
        store("visitor", AccountStatus.ACTIVE);
        protection.ask("visitor");
        protection.ask("visitor");
        assertThatThrownBy(() -> protection.ask("visitor")).isInstanceOf(DomainException.class);
    }

    @Test
    void reportingHasALimit() {
        final Account member = store("member", AccountStatus.ACTIVE);
        assertThat(protection.reporter("member").id()).isEqualTo(member.id());
        protection.reporter("member");
        assertThatThrownBy(() -> protection.reporter("member")).isInstanceOf(DomainException.class);
    }

    @Test
    void aCodeFindsOneAccountAndANameNone() {
        final Account member = store("member", AccountStatus.SUSPENDED);
        assertThat(protection.findByCode(" " + member.code() + " ").orElseThrow().id()).isEqualTo(member.id());
        assertThat(protection.findByCode("member")).isEmpty();
        assertThat(protection.findByCode(null)).isEmpty();
        assertThat(protection.isSuspended(member.id())).isTrue();
        assertThat(protection.isSuspended(UUID.randomUUID())).isFalse();
    }

    private Account store(String subject, AccountStatus status) {
        return accounts.createIfAbsent(new Account(UUID.randomUUID(), subject, subject, status,
                VerificationStatus.VERIFIED));
    }

    private void give(Account account, Role role) {
        roles.stored.add(new RoleAssignment(UUID.randomUUID(), account.id(), role, null, null, NOW, null));
    }
}

package com.koinonia.access.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.VerificationStatus;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CloseAccountUseCaseTest {
    private Instant now = Instant.parse("2026-12-29T12:00:00Z");
    private final Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    };
    private final InMemoryRoles roles = new InMemoryRoles();
    private final InMemoryAccounts accounts = new InMemoryAccounts(roles);
    private final FakeProvider provider = new FakeProvider();
    private final List<UUID> erased = new ArrayList<>();
    private final ResolveAccountUseCase resolve = new ResolveAccountUseCase(accounts);
    private final CloseAccountUseCase close = new CloseAccountUseCase(accounts, roles, provider, resolve,
            new ResolveRolesUseCase(roles, () -> Set.of("boss"), () -> true, clock), List.of(erased::add),
            unitOfWork(), clock);
    private final CloseOwnAccountUseCase own = new CloseOwnAccountUseCase(accounts, roles, () -> Set.of("boss"),
            resolve, unitOfWork(), clock);
    private Account rosa;

    @BeforeEach
    void people() {
        rosa = store("rosa", Role.WELCOME_TEAM);
        store("admin", Role.CHURCH_ADMIN);
        store("pastor", Role.PASTOR);
        store("boss", null);
    }

    @Test
    void itStopsAtOnceAndIsErasedAfterThirtyDays() {
        close.close("admin", rosa.id(), "Lo pidió", " " + rosa.code().toLowerCase() + " ");
        assertThatThrownBy(() -> resolve.resolve("rosa")).hasMessageContaining("28 de enero de 2027")
                .hasMessageNotContaining("Lo pidió");
        now = now.plus(Duration.ofDays(30));
        assertThat(close.eraseDue()).isZero();
        assertThat(erased).isEmpty();
        now = now.plus(Duration.ofDays(1));
        rejects("NOT_FOUND", () -> close.reopen("admin", rosa.id()));
        assertThat(close.eraseDue()).isOne();
        assertThat(close.eraseDue()).isZero();
        assertThat(erased).containsExactly(rosa.id());
        assertThat(provider.deleted).containsExactly("rosa");
        assertThat(roles.findCurrent(List.of(rosa.id()), now)).isEmpty();
        assertThat(accounts.findById(rosa.id()).orElseThrow().visibleName()).isEmpty();
        assertThat(accounts.findBySubject("rosa")).isEmpty();
        rejects("NOT_FOUND", () -> close.reopen("admin", rosa.id()));
    }

    @Test
    void itCanBeUndoneInTime() {
        close.close("boss", rosa.id(), "Por error", rosa.code());
        rejects("STATUS_UNCHANGED", () -> close.close("boss", rosa.id(), "Otra vez", rosa.code()));
        close.reopen("admin", rosa.id());
        assertThat(resolve.resolve("rosa").status()).isEqualTo(AccountStatus.ACTIVE);
        rejects("STATUS_UNCHANGED", () -> close.reopen("admin", rosa.id()));
        now = now.plus(Duration.ofDays(31));
        assertThat(close.eraseDue()).isZero();
        assertThat(erased).isEmpty();
    }

    @Test
    void onlyAnAdministratorWhoWritesTheRightCodeClosesIt() {
        rejects("ROLE_CHANGE_NOT_ALLOWED", () -> close.close("pastor", rosa.id(), "x", rosa.code()));
        rejects("ROLE_CHANGE_NOT_ALLOWED", () -> close.close("admin", account("boss").id(), "x", "x"));
        rejects("OWN_STATUS", () -> close.close("admin", account("admin").id(), "x", account("admin").code()));
        rejects("NOT_FOUND", () -> close.close("admin", UUID.randomUUID(), "x", "x"));
        rejects("WRONG_CODE", () -> close.close("admin", rosa.id(), "x", "00000000"));
        rejects("WRONG_CODE", () -> close.close("admin", rosa.id(), "x", null));
        rejects("INVALID_REASON", () -> close.close("admin", rosa.id(), " ", rosa.code()));
        assertThat(resolve.resolve("rosa")).isEqualTo(rosa);
    }

    @Test
    void anyoneLeavesAloneAndMayComeBackInTime() {
        rejects("WRONG_WORD", () -> own.close("rosa", "sí"));
        rejects("WRONG_WORD", () -> own.close("rosa", null));
        rejects("SUPER_ADMIN_STAYS", () -> own.close("boss", "BORRAR"));
        rejects("STATUS_UNCHANGED", () -> own.recover("rosa"));
        own.close("rosa", " borrar ");
        rejects("ACCOUNT_CLOSED_BY_OWNER", () -> resolve.resolve("rosa"));
        rejects("ACCOUNT_CLOSED_BY_OWNER", () -> own.close("rosa", "BORRAR"));
        own.recover("rosa");
        assertThat(resolve.resolve("rosa")).isEqualTo(rosa);
        own.close("rosa", "BORRAR");
        now = now.plus(Duration.ofDays(31));
        rejects("STATUS_UNCHANGED", () -> own.recover("rosa"));
        assertThat(close.eraseDue()).isOne();
        assertThat(provider.deleted).containsExactly("rosa");
        rejects("NOT_FOUND", () -> own.recover("rosa"));
    }

    @Test
    void whatTheChurchClosedOnlyTheChurchOpens() {
        close.close("admin", rosa.id(), "Lo pidió", rosa.code());
        rejects("ACCOUNT_NOT_ACTIVE", () -> resolve.resolve("rosa"));
        rejects("STATUS_UNCHANGED", () -> own.recover("rosa"));
        close.reopen("admin", rosa.id());
        own.close("rosa", "BORRAR");
        close.reopen("admin", rosa.id());
        assertThat(resolve.resolve("rosa").status()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void aFailureOfTheProviderIsNotHidden() {
        close.close("admin", rosa.id(), "Lo pidió", rosa.code());
        now = now.plus(Duration.ofDays(30));
        now = now.plus(Duration.ofDays(1));
        provider.down = true;
        rejects("IDENTITY_UNAVAILABLE", close::eraseDue);
    }

    private static UnitOfWork unitOfWork() {
        return new UnitOfWork() {
            @Override
            public <T> T run(Supplier<T> work) {
                return work.get();
            }
        };
    }

    private Account store(String subject, Role role) {
        final Account account = accounts.createIfAbsent(new Account(UUID.randomUUID(), subject, subject,
                AccountStatus.ACTIVE, VerificationStatus.VERIFIED));
        if (role != null) {
            roles.save(new RoleAssignment(UUID.randomUUID(), account.id(), role, null, null, now, null));
        }
        return account;
    }

    private Account account(String subject) {
        return accounts.findBySubject(subject).orElseThrow();
    }

    private static void rejects(String code, ThrowingCallable call) {
        assertThatThrownBy(call).extracting("code").isEqualTo(code);
    }
}

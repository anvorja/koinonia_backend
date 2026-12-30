package com.koinonia.access.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.AuthenticatorRemoval;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.VerificationStatus;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.usecase.TellAuthenticatorRemovedUseCase;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RemoveAuthenticatorUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryRoles roles = new InMemoryRoles();
    private final InMemoryAccounts accounts = new InMemoryAccounts(roles);
    private final FakeProvider provider = new FakeProvider();
    private final List<AuthenticatorRemoval> written = new ArrayList<>();
    private final List<String> closed = new ArrayList<>();
    private final List<UUID> told = new ArrayList<>();
    private boolean secondFactor = true;
    private final RemoveAuthenticatorUseCase remove = new RemoveAuthenticatorUseCase(accounts, written::add, provider,
            closed::add, new ResolveAccountUseCase(accounts),
            new ResolveRolesUseCase(roles, () -> Set.of("boss"), () -> secondFactor, clock),
            List.of(new TellAuthenticatorRemovedUseCase((kind, people) -> {
                assertThat(kind).isEqualTo(NoticeKind.AUTHENTICATOR_REMOVED);
                told.addAll(people);
            })),
            new UnitOfWork() {
                @Override
                public <T> T run(Supplier<T> work) {
                    return work.get();
                }
            }, clock);
    private Account rosa;

    @BeforeEach
    void people() {
        rosa = store("rosa", Role.WELCOME_TEAM);
        store("admin", Role.CHURCH_ADMIN);
        store("other-admin", Role.CHURCH_ADMIN);
        store("pastor", Role.PASTOR);
        store("boss", null);
        provider.protectedOnes.addAll(List.of("rosa", "admin", "other-admin", "boss"));
    }

    @Test
    void itIsRemovedWrittenDownAndTold() {
        remove.remove("admin", rosa.id(), " " + rosa.code().toLowerCase() + " ");
        assertThat(provider.protectedOnes).doesNotContain("rosa");
        assertThat(written).containsExactly(new AuthenticatorRemoval(rosa.id(), account("admin").id(), NOW));
        assertThat(closed).containsExactly("rosa");
        assertThat(told).containsExactly(rosa.id());
        rejects("NO_AUTHENTICATOR", "admin", rosa, rosa.code());
        remove.remove("boss", account("admin").id(), account("admin").code());
        assertThat(provider.protectedOnes).containsExactly("other-admin", "boss");
    }

    @Test
    void nobodyGoesAroundTheRules() {
        rejects("ROLE_CHANGE_NOT_ALLOWED", "pastor", rosa, rosa.code());
        rejects("OWN_STATUS", "admin", account("admin"), account("admin").code());
        rejects("OWN_STATUS", "boss", account("boss"), account("boss").code());
        rejects("ROLE_CHANGE_NOT_ALLOWED", "admin", account("boss"), account("boss").code());
        rejects("ROLE_CHANGE_NOT_ALLOWED", "admin", account("other-admin"), account("other-admin").code());
        rejects("WRONG_CODE", "admin", rosa, "00000000");
        rejects("WRONG_CODE", "admin", rosa, null);
        rejects("NOT_FOUND", () -> remove.remove("admin", UUID.randomUUID(), "x"));
        secondFactor = false;
        assertThatThrownBy(() -> remove.remove("admin", rosa.id(), rosa.code())).isNotNull();
        assertThat(provider.protectedOnes).hasSize(4);
        assertThat(written).isEmpty();
    }

    private Account store(String subject, Role role) {
        final Account account = accounts.createIfAbsent(new Account(UUID.randomUUID(), subject, subject,
                AccountStatus.ACTIVE, VerificationStatus.VERIFIED));
        if (role != null) {
            roles.save(new RoleAssignment(UUID.randomUUID(), account.id(), role, null, null, NOW, null));
        }
        return account;
    }

    private Account account(String subject) {
        return accounts.findBySubject(subject).orElseThrow();
    }

    private void rejects(String code, String subject, Account target, String written) {
        rejects(code, () -> remove.remove(subject, target.id(), written));
    }

    private static void rejects(String code, ThrowingCallable call) {
        assertThatThrownBy(call).extracting("code").isEqualTo(code);
    }
}

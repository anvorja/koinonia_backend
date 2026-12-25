package com.koinonia.access.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.AccountOpener.Opened;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.VerificationStatus;
import com.koinonia.access.model.gateways.CredentialProvider;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OpenAccountUseCaseTest {
    private static final String EMAIL = "ana@ejemplo.test";

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-25T12:00:00Z"), ZoneOffset.UTC);
    private final InMemoryRoles roles = new InMemoryRoles();
    private final InMemoryAccounts accounts = new InMemoryAccounts(roles);
    private final Provider provider = new Provider();
    private final OpenAccountUseCase open = new OpenAccountUseCase(accounts, provider,
            new ResolveAccountUseCase(accounts), new ResolveRolesUseCase(roles, "boss"::equals, () -> true, clock),
            new Immediate(), clock);

    @BeforeEach
    void theOffice() {
        final Account secretary = accounts.createIfAbsent(new Account(UUID.randomUUID(), "secretary", "Rosa",
                AccountStatus.ACTIVE, VerificationStatus.VERIFIED));
        roles.stored.add(new RoleAssignment(UUID.randomUUID(), secretary.id(), Role.SECRETARY, null, null,
                clock.instant(), null));
    }

    @Test
    void theAccountIsVerifiedAndOnlyTheProviderKnowsThePassword() {
        final Opened opened = open.open("secretary", EMAIL, "Ana " + "Prueba ".repeat(12).strip());
        assertThat(opened.temporaryPassword()).hasSizeGreaterThanOrEqualTo(12)
                .isEqualTo(provider.passwords.get("sub-" + EMAIL));
        assertThat(opened.toString()).doesNotContain(opened.temporaryPassword());
        assertThat(accounts.findById(opened.accountId())).get().satisfies(account -> {
            assertThat(account.isVerified()).isTrue();
            assertThat(account.displayName()).startsWith("Ana Prueba").hasSizeLessThanOrEqualTo(60);
        });
        final Opened again = open.renew("secretary", opened.accountId());
        assertThat(again.temporaryPassword()).isNotEqualTo(opened.temporaryPassword());
        provider.chosen = true;
        assertRejected("ACCESS_ALREADY_USED", () -> open.renew("secretary", opened.accountId()));
    }

    @Test
    void anAttemptThatStoppedHalfwayCanBeRepeatedButAnotherAccountIsNeverTaken() {
        provider.passwords.put("sub-" + EMAIL, "old");
        final Opened opened = open.open("secretary", EMAIL, "Ana Prueba");
        assertThat(provider.passwords).containsValue(opened.temporaryPassword());
        assertRejected("EMAIL_IN_USE", () -> open.open("secretary", EMAIL, "Otra Persona"));
        accounts.bySubject.remove("sub-" + EMAIL);
        provider.chosen = true;
        assertRejected("EMAIL_IN_USE", () -> open.open("secretary", EMAIL, "Ana Prueba"));
    }

    @Test
    void onlyThoseWhoVerifyPeopleOpenAccounts() {
        assertRejected("ROLE_CHANGE_NOT_ALLOWED", () -> open.open("rosa", EMAIL, "Ana Prueba"));
        assertRejected("ROLE_CHANGE_NOT_ALLOWED", () -> open.renew("rosa", UUID.randomUUID()));
        assertThatThrownBy(() -> open.renew("secretary", UUID.randomUUID())).isInstanceOf(RuntimeException.class);
        assertThat(provider.passwords).isEmpty();
    }

    private static void assertRejected(String code, Runnable action) {
        assertThatThrownBy(action::run).extracting("code").isEqualTo(code);
    }

    private static final class Provider implements CredentialProvider {
        private final Map<String, String> passwords = new HashMap<>();
        private boolean chosen;

        @Override
        public Optional<String> create(String email, String name, String temporaryPassword) {
            return passwords.putIfAbsent("sub-" + email, temporaryPassword) == null
                    ? Optional.of("sub-" + email) : Optional.empty();
        }

        @Override
        public Optional<String> findUnused(String email) {
            return chosen ? Optional.empty() : Optional.of("sub-" + email);
        }

        @Override
        public boolean renew(String subject, String temporaryPassword) {
            return !chosen && passwords.put(subject, temporaryPassword) != null;
        }
    }

    private static final class Immediate implements UnitOfWork {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }
}

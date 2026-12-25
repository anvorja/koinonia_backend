package com.koinonia.access.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.model.Account;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class CleanAccessUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");

    private final InMemoryAccounts accounts = new InMemoryAccounts(new InMemoryRoles());
    private final FakeProvider provider = new FakeProvider();
    private final InMemoryTemporaryAccess temporary = new InMemoryTemporaryAccess();
    private final CleanAccessUseCase clean = new CleanAccessUseCase(accounts, provider, temporary, new Immediate(),
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void onlyWhatReachedItsDateEnds() {
        temporary.save(accounts.createIfAbsent(Account.visitor(UUID.randomUUID(), "old")).id(), NOW);
        temporary.save(accounts.createIfAbsent(Account.visitor(UUID.randomUUID(), "new")).id(), NOW.plusSeconds(1));
        assertThat(clean.endTemporaryPasswords()).isOne();
        assertThat(provider.expired).containsExactly("old");
        assertThat(clean.endTemporaryPasswords()).isZero();
    }

    @Test
    void anAccessRenewedInTheMeantimeStays() {
        final UUID account = accounts.createIfAbsent(Account.visitor(UUID.randomUUID(), "old")).id();
        temporary.save(account, NOW);
        final CleanAccessUseCase late = new CleanAccessUseCase(accounts, provider, temporary, new UnitOfWork() {
            @Override
            public <T> T run(Supplier<T> work) {
                temporary.save(account, NOW.plusSeconds(60));
                return work.get();
            }
        }, Clock.fixed(NOW, ZoneOffset.UTC));
        assertThat(late.endTemporaryPasswords()).isZero();
        assertThat(provider.expired).isEmpty();
    }

    @Test
    void aFailureOfTheProviderIsNotHidden() {
        provider.down = true;
        temporary.save(accounts.createIfAbsent(Account.visitor(UUID.randomUUID(), "old")).id(), NOW);
        assertThatThrownBy(clean::endTemporaryPasswords).extracting("code").isEqualTo("IDENTITY_UNAVAILABLE");
    }

    @Test
    void anAbandonedRegistrationIsDeletedButNeverAnAccountInUse() {
        final Instant old = NOW.minus(Duration.ofDays(3));
        provider.unconfirmed.put("invented", old);
        provider.unconfirmed.put("recent", NOW.minus(Duration.ofDays(1)));
        provider.unconfirmed.put("member", old);
        accounts.createIfAbsent(Account.visitor(UUID.randomUUID(), "member"));
        assertThat(clean.deleteUnconfirmed()).isOne();
        assertThat(provider.unconfirmed).containsOnlyKeys("recent", "member");
    }

    private static final class Immediate implements UnitOfWork {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }
}

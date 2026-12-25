package com.koinonia.access.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.shared.ErrorKind;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class AccountTest {
    private final Account visitor = Account.visitor(UUID.randomUUID(), "subject");

    @Test
    void aNewAccountIsAnUnverifiedVisitorWithoutCommunityAccess() {
        assertThat(visitor.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(visitor.verification()).isEqualTo(VerificationStatus.NOT_STARTED);
        assertThat(visitor.visibleName()).isEmpty();
        assertThat(visitor.canUseCommunity()).isFalse();
        assertThat(visitor.requireActive()).isSameAs(visitor);
    }

    @Test
    void theCodeIsShortAndEasyToReadAloud() {
        final UUID id = UUID.fromString("6f1c1f0e-0000-4000-8000-00004ab37c9d");
        assertThat(Account.visitor(id, "s").code()).isEqualTo("4AB37C9D");
    }

    @Test
    void renameNormalizesSpaces() {
        assertThat(visitor.rename("  Ana   María ").visibleName()).contains("Ana María");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "1234567890123456789012345678901234567890123456789012345678901"})
    void renameRejectsEmptyOrLongNames(String name) {
        assertThatThrownBy(() -> visitor.rename(name)).isInstanceOfSatisfying(InvalidDisplayNameException.class,
                error -> {
                    assertThat(error.getCode()).isEqualTo(InvalidDisplayNameException.CODE);
                    assertThat(error.getKind()).isEqualTo(ErrorKind.INVALID);
                });
    }

    @ParameterizedTest
    @EnumSource(value = AccountStatus.class, names = {"SUSPENDED", "CLOSED"})
    void anInactiveAccountLosesEverythingEvenIfVerified(AccountStatus status) {
        final Account account = new Account(UUID.randomUUID(), "s", "Ana", status, VerificationStatus.VERIFIED);
        assertThat(account.canUseCommunity()).isFalse();
        assertThatThrownBy(account::requireActive).isInstanceOf(AccountNotActiveException.class);
    }

    @ParameterizedTest
    @EnumSource(VerificationStatus.class)
    void onlyVerifiedAccountsUseTheCommunity(VerificationStatus verification) {
        final Account account = new Account(UUID.randomUUID(), "s", "Ana", AccountStatus.ACTIVE, verification);
        assertThat(account.canUseCommunity()).isEqualTo(verification == VerificationStatus.VERIFIED);
    }
}

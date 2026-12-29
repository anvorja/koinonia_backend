package com.koinonia.access.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountNotActiveException;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.VerificationStatus;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccessUseCasesTest {
    private final InMemoryAccounts accounts = new InMemoryAccounts(new InMemoryRoles());
    private final ResolveAccountUseCase resolve = new ResolveAccountUseCase(accounts);
    private final RenameAccountUseCase rename = new RenameAccountUseCase(accounts, resolve);
    private final CheckCommunityAccessUseCase access = new CheckCommunityAccessUseCase(accounts,
            new ResolveRolesUseCase(new InMemoryRoles(), () -> Set.of("boss"), () -> true, Clock.systemUTC()));

    @Test
    void theFirstSignInCreatesOneVisitorAndTheNextOnesReuseIt() {
        final Account first = resolve.resolve("ana");
        assertThat(resolve.resolve("ana").id()).isEqualTo(first.id());
        assertThat(accounts.bySubject).hasSize(1);
        assertThat(access.isGranted("ana")).isFalse();
    }

    @Test
    void aSuspendedAccountCannotReadOrChangeItsProfile() {
        store("ana", AccountStatus.SUSPENDED, VerificationStatus.VERIFIED);
        assertThatThrownBy(() -> resolve.resolve("ana")).isInstanceOf(AccountNotActiveException.class);
        assertThatThrownBy(() -> rename.rename("ana", "Otra")).isInstanceOf(AccountNotActiveException.class);
        assertThat(access.isGranted("ana")).isFalse();
    }

    @Test
    void otherModulesLearnWhoSomeoneIsButOnlyTheOfficeKeepsRecords() {
        final IdentifyPeopleUseCase people = new IdentifyPeopleUseCase(accounts, resolve,
                new ResolveRolesUseCase(new InMemoryRoles(), () -> Set.of("boss"), () -> true, Clock.systemUTC()),
                () -> Set.of("boss"));
        store("ana", AccountStatus.ACTIVE, VerificationStatus.VERIFIED);
        store("boss", AccountStatus.ACTIVE, VerificationStatus.VERIFIED);
        store("luis", AccountStatus.ACTIVE, VerificationStatus.NOT_STARTED);
        assertThat(people.findAll(List.of(people.caller("ana").id()))).containsExactly(people.caller("ana"));
        assertThat(people.recordKeeper("boss")).isEqualTo(people.caller("boss"));
        assertThatThrownBy(() -> people.recordKeeper("ana")).hasMessageContaining("permiso");
        assertThat(people.isInCommunity(people.caller("ana").id())).isTrue();
        assertThat(people.isInCommunity(people.caller("luis").id())).isFalse();
        assertThat(people.isInCommunity(UUID.randomUUID())).isFalse();
        assertThat(people.isInCommunity(people.caller("boss").id())).isFalse();
        assertThat(people.everyone()).containsExactly(people.caller("ana").id());
    }

    @Test
    void whoRunsThePlatformTakesNoPartWithThatAccount() {
        final KeepTechnicalAccountsOutUseCase keepOut = new KeepTechnicalAccountsOutUseCase(() -> Set.of("boss"));
        assertThatThrownBy(() -> keepOut.check("boss")).hasMessageContaining("cuenta personal");
        assertThatCode(() -> keepOut.check("ana")).doesNotThrowAnyException();
    }

    @Test
    void renamingChangesOnlyTheCaller() {
        resolve.resolve("luis");
        assertThat(rename.rename("ana", " Ana ").visibleName()).contains("Ana");
        assertThat(resolve.resolve("ana").visibleName()).contains("Ana");
        assertThat(resolve.resolve("luis").visibleName()).isEmpty();
    }

    @Test
    void communityAccessNeedsAKnownAndVerifiedAccount() {
        store("ana", AccountStatus.ACTIVE, VerificationStatus.VERIFIED);
        assertThat(access.isGranted("ana")).isTrue();
        assertThat(access.isGranted("desconocida")).isFalse();
        assertThat(access.isGranted(null)).isFalse();
        store("boss", AccountStatus.ACTIVE, VerificationStatus.NOT_STARTED);
        assertThat(access.isGranted("boss")).isFalse();
        assertThat(access.canRead("boss")).isTrue();
        assertThat(access.canRead("ana")).isTrue();
        assertThat(access.canRead(null)).isFalse();
    }

    private void store(String subject, AccountStatus status, VerificationStatus verification) {
        accounts.bySubject.put(subject, new Account(UUID.randomUUID(), subject, "Ana", status, verification));
    }
}

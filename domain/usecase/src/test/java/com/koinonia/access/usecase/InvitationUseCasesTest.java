package com.koinonia.access.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.AttemptLimit;
import com.koinonia.access.model.Invitation;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.TooManyAttemptsException;
import com.koinonia.access.model.VerificationStatus;
import com.koinonia.access.model.gateways.InvitationRepository;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InvitationUseCasesTest {
    private boolean secondFactor = true;
    private final InMemoryRoles roles = new InMemoryRoles();
    private final InMemoryAccounts accounts = new InMemoryAccounts(roles);
    private final InMemoryInvitations stored = new InMemoryInvitations();
    private final MovableClock clock = new MovableClock();
    private final UnitOfWork unitOfWork = new Immediate();
    private final ResolveAccountUseCase resolveAccount = new ResolveAccountUseCase(accounts);
    private final ResolveRolesUseCase resolveRoles =
            new ResolveRolesUseCase(roles, () -> Set.of("boss"), () -> secondFactor, clock);
    private final LimitAttemptsUseCase limitAttempts = new LimitAttemptsUseCase(new InMemoryAttempts(),
            action -> new AttemptLimit(3, Duration.ofMinutes(15)), clock);
    private final ManageInvitationsUseCase manage =
            new ManageInvitationsUseCase(accounts, stored, resolveAccount, resolveRoles, limitAttempts, clock);
    private final AcceptInvitationUseCase accept =
            new AcceptInvitationUseCase(accounts, stored, resolveAccount, resolveRoles, limitAttempts, unitOfWork,
                    clock);
    private final ChangeVerificationUseCase verify =
            new ChangeVerificationUseCase(accounts, roles, resolveAccount, resolveRoles, unitOfWork, clock);

    private final SuspendAccountUseCase suspend =
            new SuspendAccountUseCase(accounts, roles, resolveAccount, resolveRoles, unitOfWork, clock);

    private Account secretary;

    @BeforeEach
    void people() {
        secretary = store("secretary", VerificationStatus.VERIFIED);
        roles.stored.add(new RoleAssignment(UUID.randomUUID(), secretary.id(), Role.SECRETARY, null, null,
                clock.now, null));
    }

    @Test
    void anInvitationVerifiesOneAccountOnce() {
        final String code = invite();
        assertThat(accept.accept("rosa", code.toLowerCase()).verification()).isEqualTo(VerificationStatus.VERIFIED);
        assertThat(accounts.changes).singleElement()
                .satisfies(change -> assertThat(change.invitationId()).isNotNull());
        assertRejected("INVITATION_NOT_VALID", () -> accept.accept("other", code));
        assertThat(resolveAccount.resolve("other").isVerified()).isFalse();
        assertThat(manage.latest("secretary")).singleElement().satisfies(listed -> {
            assertThat(listed.status()).isEqualTo(Invitation.Status.USED);
            assertThat(listed.usedBy().subject()).isEqualTo("rosa");
            assertThat(listed.createdBy()).isEqualTo(secretary);
        });
    }

    @Test
    void unknownExpiredAndCancelledCodesGetTheSameAnswer() {
        assertRejected("INVITATION_NOT_VALID", () -> accept.accept("rosa", "hola"));
        assertRejected("INVITATION_NOT_VALID", () -> accept.accept("rosa", "ABCD-1234-EFGH-5678"));
        final String cancelled = invite();
        manage.cancel("secretary", manage.latest("secretary").getFirst().invitation().id());
        assertRejected("INVITATION_NOT_VALID", () -> accept.accept("rosa", cancelled));
        final String expired = invite();
        clock.now = clock.now.plus(Duration.ofDays(7));
        assertRejected("INVITATION_NOT_VALID", () -> accept.accept("rosa", expired));
    }

    @Test
    void theInvitationsOfSomeoneWhoLostTheirRoleStopWorking() {
        final String code = invite();
        roles.stored.clear();
        assertRejected("INVITATION_NOT_VALID", () -> accept.accept("rosa", code));
    }

    @Test
    void anInvitationIsNotSpentByWhoDoesNotNeedItNorRecoversAWithdrawnVerification() {
        final String code = invite();
        assertRejected("ALREADY_VERIFIED", () -> accept.accept("secretary", code));
        store("withdrawn", VerificationStatus.REVOKED);
        assertRejected("VERIFICATION_NEEDS_REVIEW", () -> accept.accept("withdrawn", code));
        assertThat(accept.accept("rosa", code).isVerified()).isTrue();
    }

    @Test
    void onlyThoseWhoVerifyPeopleManageInvitations() {
        assertRejected("ROLE_CHANGE_NOT_ALLOWED", () -> manage.create("rosa", "Rosa"));
        assertRejected("ROLE_CHANGE_NOT_ALLOWED", () -> manage.latest("rosa"));
        assertRejected("ROLE_CHANGE_NOT_ALLOWED", () -> manage.cancel("rosa", UUID.randomUUID()));
        assertRejected("INVITATION_NOT_PENDING", () -> manage.cancel("secretary", UUID.randomUUID()));
        assertThat(manage.create("boss", "Primer pastor").code()).isNotNull();
    }

    @Test
    void aVerificationCanBeWithdrawnAndGivenBack() {
        final Account rosa = store("rosa", VerificationStatus.VERIFIED);
        verify.change("secretary", rosa.id(), false);
        assertThat(accounts.bySubject.get("rosa").verification()).isEqualTo(VerificationStatus.REVOKED);
        assertRejected("VERIFICATION_UNCHANGED", () -> verify.change("secretary", rosa.id(), false));
        verify.change("secretary", rosa.id(), true);
        assertThat(accounts.bySubject.get("rosa").isVerified()).isTrue();
        assertThat(accounts.changes).hasSize(2)
                .allSatisfy(change -> assertThat(change.changedBy()).isEqualTo(secretary.id()));
        assertRejected("NOT_FOUND", () -> verify.change("secretary", UUID.randomUUID(), true));
        assertRejected("ROLE_CHANGE_NOT_ALLOWED", () -> verify.change("rosa", secretary.id(), false));
    }

    @Test
    void verifyingSomeoneAlreadyVerifiedChangesNothing() {
        final Account rosa = store("rosa", VerificationStatus.REVOKED);
        assertThat(verify.wasWithdrawn(rosa.id())).isTrue();
        verify.verify("secretary", rosa.id());
        verify.verify("secretary", rosa.id());
        assertThat(accounts.changes).hasSize(1);
        assertThat(verify.wasWithdrawn(rosa.id())).isFalse();
        assertThat(verify.wasWithdrawn(UUID.randomUUID())).isFalse();
    }

    @Test
    void aPrivilegedRoleWaitsForTheSecondFactor() {
        final String code = invite();
        secondFactor = false;
        assertRejected("SECOND_FACTOR_REQUIRED", () -> manage.latest("secretary"));
        assertRejected("ROLE_CHANGE_NOT_ALLOWED", () -> manage.latest("rosa"));
        // The session of the guest says nothing about the person who invited them.
        assertThat(accept.accept("rosa", code).isVerified()).isTrue();
    }

    @Test
    void aSuspensionKeepsItsReasonAndCanEnd() {
        final Account rosa = store("rosa", VerificationStatus.VERIFIED);
        suspend.suspend("boss", rosa.id(), "  Cuenta robada ", null);
        assertThatThrownBy(() -> resolveAccount.resolve("rosa")).isInstanceOf(DomainException.class);
        assertRejected("STATUS_UNCHANGED", () -> suspend.suspend("boss", rosa.id(), "Otra vez", null));
        assertThat(suspend.suspensions(caller("boss"), List.of(rosa.id())).get(rosa.id()).reason())
                .isEqualTo("Cuenta robada");
        assertThat(suspend.suspensions(caller("secretary"), List.of(rosa.id()))).isEmpty();
        suspend.reactivate("boss", rosa.id());
        assertThat(resolveAccount.resolve("rosa").isVerified()).isTrue();
        assertRejected("STATUS_UNCHANGED", () -> suspend.reactivate("boss", rosa.id()));
    }

    @Test
    void aSuspensionWithADayEndsByItself() {
        final Account rosa = store("rosa", VerificationStatus.VERIFIED);
        suspend.suspend("boss", rosa.id(), "Pausa", clock.now.plus(Duration.ofDays(7)));
        assertThatThrownBy(() -> resolveAccount.resolve("rosa")).hasMessageContaining("suspendida hasta el")
                .hasMessageNotContaining("Pausa");
        assertThat(suspend.endLapsed()).isZero();
        clock.now = clock.now.plus(Duration.ofDays(7));
        assertThat(suspend.endLapsed()).isEqualTo(1);
        assertThat(resolveAccount.resolve("rosa").isVerified()).isTrue();
        assertThat(accounts.statusChanges.getLast().changedBy()).isNull();
    }

    @Test
    void onlyThoseWhoMaySuspendDoIt() {
        final Account rosa = store("rosa", VerificationStatus.VERIFIED);
        assertRejected("ROLE_CHANGE_NOT_ALLOWED", () -> suspend.suspend("secretary", rosa.id(), "x", null));
        assertRejected("NOT_FOUND", () -> suspend.suspend("boss", UUID.randomUUID(), "x", null));
        for (final String reason : new String[] {null, " ", "a".repeat(301)}) {
            assertRejected("INVALID_REASON", () -> suspend.suspend("boss", rosa.id(), reason, null));
        }
    }

    @Test
    void tooManyCodesMakeOnlyThatAccountWait() {
        final String code = invite();
        // A text that cannot be a code teaches nothing, so typing mistakes are free.
        for (int i = 0; i < 5; i++) {
            assertRejected("INVITATION_NOT_VALID", () -> accept.accept("rosa", "hola"));
        }
        for (int i = 0; i < 3; i++) {
            assertRejected("INVITATION_NOT_VALID", () -> accept.accept("rosa", "ABCD-1234-EFGH-5678"));
        }
        clock.now = clock.now.plus(Duration.ofSeconds(61));
        assertThatThrownBy(() -> accept.accept("rosa", code))
                .isInstanceOfSatisfying(TooManyAttemptsException.class, error -> {
                    assertThat(error.getMessage()).contains("Espera 14 minutos");
                    assertThat(error.retryAfterSeconds()).isEqualTo(839);
                    assertThat(error.auditText()).startsWith("INVITATION_USE by account ");
                });
        assertThat(accept.accept("luis", code).isVerified()).isTrue();
        final String another = invite();
        clock.now = clock.now.plus(Duration.ofSeconds(839));
        assertThat(accept.accept("rosa", another).isVerified()).isTrue();
    }

    @Test
    void creatingInvitationsHasALimitToo() {
        for (int i = 0; i < 3; i++) {
            invite();
        }
        assertRejected("INVALID_INVITEE", () -> manage.create("secretary", " "));
        assertRejected("TOO_MANY_ATTEMPTS", this::invite);
        assertThat(manage.latest("secretary")).hasSize(3);
    }

    private AccountRoles caller(String name) {
        return resolveRoles.ofCaller(resolveAccount.resolve(name));
    }

    private String invite() {
        return manage.create("secretary", "Rosa Lara").code().formatted();
    }

    private Account store(String name, VerificationStatus verification) {
        final Account account = new Account(UUID.randomUUID(), name, name, AccountStatus.ACTIVE, verification);
        accounts.bySubject.put(name, account);
        return account;
    }

    private static void assertRejected(String code, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(DomainException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }

    private static final class InMemoryInvitations implements InvitationRepository {
        private final Map<String, Invitation> byHash = new LinkedHashMap<>();

        @Override
        public void save(Invitation invitation, String codeHash) {
            byHash.put(codeHash, invitation);
        }

        @Override
        public Optional<Invitation> lockByCodeHash(String codeHash) {
            return Optional.ofNullable(byHash.get(codeHash));
        }

        @Override
        public void markUsed(UUID id, UUID accountId, Instant when) {
            replace(id, accountId, null);
        }

        @Override
        public boolean cancel(UUID id, UUID cancelledBy, Instant when) {
            return replace(id, null, when);
        }

        @Override
        public List<Invitation> findLatest(int limit) {
            return List.copyOf(byHash.values());
        }

        private boolean replace(UUID id, UUID usedBy, Instant cancelledAt) {
            final boolean known = byHash.values().stream().anyMatch(old -> old.id().equals(id));
            byHash.replaceAll((hash, old) -> old.id().equals(id) ? new Invitation(id, old.invitee(), old.createdBy(),
                    old.createdAt(), old.expiresAt(), usedBy, cancelledAt) : old);
            return known;
        }
    }

    private static final class MovableClock extends Clock {
        private Instant now = Instant.parse("2026-12-25T12:00:00Z");

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private static final class Immediate implements UnitOfWork {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }
}

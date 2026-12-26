package com.koinonia.people.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.people.model.Baptism;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.PeopleException;
import com.koinonia.people.model.RecordExport;
import com.koinonia.people.model.RecordExport.Field;
import com.koinonia.people.model.RecordFacts;
import com.koinonia.people.model.gateways.ExportRepository;
import com.koinonia.people.model.gateways.PeopleSheetWriter;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ExportRecordsUseCaseTest {
    private static final String WHY = "Invitar al retiro de miembros";
    private static final LocalDate GROWN = LocalDate.of(1990, 5, 14);
    private static final Identity KEEPER = new Identity(UUID.randomUUID(), "Marta", "AAAA0001");
    private static final byte[] FILE = {1};

    private final People people = mock(People.class);
    private final Quotas quotas = mock(Quotas.class);
    private final Consents consents = mock(Consents.class);
    private final InMemoryRecords records = new InMemoryRecords();
    private final ExportRepository exports = mock(ExportRepository.class);
    private final PeopleSheetWriter writer = mock(PeopleSheetWriter.class);
    private final ExportRecordsUseCase export = new ExportRecordsUseCase(people, quotas, consents, records, exports,
            writer, Clock.fixed(Instant.parse("2026-12-26T12:00:00Z"), ZoneOffset.UTC));

    @BeforeEach
    void office() {
        when(people.recordKeeper("marta")).thenReturn(KEEPER);
        when(writer.write(any(), any())).thenReturn(FILE);
    }

    @Test
    void onlyKnownAdultsLeaveAndTheEmailOnlyOfWhoAllowsIt() {
        final UUID allows = UUID.randomUUID();
        when(consents.given(any())).thenReturn(Set.of());
        when(consents.given(allows)).thenReturn(Set.of(Purpose.CHURCH_CONTACT));
        final UUID ana = add("Ana", GROWN, Membership.MEMBER, null);
        final UUID eva = add("Eva", GROWN, Membership.MEMBER, allows);
        final UUID leo = add("Leo", GROWN, Membership.MEMBER, UUID.randomUUID());
        add("Niño", LocalDate.of(2015, 1, 1), Membership.MEMBER, null);
        add("Sin fecha", null, Membership.MEMBER, null);
        add("Otra", GROWN, Membership.INACTIVE, null);

        assertThat(export.export("marta", " " + WHY + " ", Set.of(Membership.MEMBER),
                Set.of(Field.EMAIL, Field.MEMBERSHIP))).isEqualTo(FILE);

        verify(writer).write(List.of("Nombre", "Membresía", "Correo"), List.of(
                List.of("Ana", "Miembro", "ana@ejemplo.test"), List.of("Eva", "Miembro", "eva@ejemplo.test"),
                List.of("Leo", "Miembro", "")));
        final ArgumentCaptor<RecordExport> kept = ArgumentCaptor.forClass(RecordExport.class);
        verify(exports).add(kept.capture());
        assertThat(kept.getValue().people()).containsExactly(ana, eva, leo);
        assertThat(kept.getValue().leftOut()).isEqualTo(2);
        assertThat(kept.getValue().reason()).isEqualTo(WHY);
        assertThat(kept.getValue().exportedBy()).isEqualTo(KEEPER.id());

        when(exports.findLatest(ExportRecordsUseCase.SHOWN)).thenReturn(List.of(kept.getValue()));
        when(people.findAll(List.of(KEEPER.id()))).thenReturn(List.of(KEEPER));
        assertThat(export.latest("marta")).containsExactly(
                new ExportRecordsUseCase.Done(kept.getValue(), KEEPER));
    }

    @Test
    void withoutAReasonAMembershipOrPeopleNothingLeaves() {
        add("Niño", LocalDate.of(2015, 1, 1), Membership.MEMBER, null);
        assertThatThrownBy(() -> export.export("marta", "corto", Set.of(Membership.MEMBER), Set.of()))
                .isInstanceOf(PeopleException.class).hasMessageContaining("Motivo");
        verify(quotas, never()).exportRecords(any());
        assertThatThrownBy(() -> export.export("marta", WHY, Set.of(), Set.of()))
                .isInstanceOf(PeopleException.class).hasMessageContaining("membresía");
        assertThatThrownBy(() -> export.export("marta", WHY, Set.of(Membership.MEMBER), Set.of()))
                .isInstanceOf(PeopleException.class).hasMessageContaining("mayores de edad");
        doThrow(new IllegalStateException("too many")).when(quotas).exportRecords("marta");
        assertThatThrownBy(() -> export.export("marta", WHY, Set.of(Membership.MEMBER), Set.of()))
                .isInstanceOf(IllegalStateException.class);
        verify(exports, never()).add(any());
    }

    private UUID add(String name, LocalDate birth, Membership membership, UUID account) {
        final UUID id = UUID.randomUUID();
        records.stored.put(id, new OfficialRecord(id, account, null, new RecordFacts(name, birth, membership, null,
                null, Baptism.UNVERIFIED, null, name.toLowerCase(Locale.ROOT) + "@ejemplo.test", null, null,
                null, "Calle Inventada 1"), false, 1));
        return id;
    }
}

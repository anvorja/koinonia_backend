package com.koinonia.people.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.people.model.RecordExport.Field;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RecordExportTest {
    private static final LocalDate DAY = LocalDate.of(2020, 3, 1);

    @ParameterizedTest
    @CsvSource({
        "NEWCOMER, Nuevo congregante, CONFIRMED, Confirmado", "RECOGNIZED, Congregante, UNVERIFIED, Sin verificar",
        "MEMBER, Miembro, NOT_BAPTIZED, No se ha bautizado", "INACTIVE, Inactivo, CONFIRMED, Confirmado",
    })
    void theRowSaysItInWordsAndNeverTheAddressOrTheBirthDate(Membership membership, String shown, Baptism baptism,
                                                             String said) {
        final OfficialRecord ana = new OfficialRecord(UUID.randomUUID(), null, "K-1", new RecordFacts("Ana Prueba",
                LocalDate.of(1990, 5, 14), membership, DAY, DAY, baptism, null, "ana@ejemplo.test", "San Nicolás",
                "Docente", null, "Calle Inventada 1"), false, 1);
        final RecordExport export = RecordExport.of("Actualizar los datos", List.of(membership),
                EnumSet.allOf(Field.class), List.of(ana), 0, UUID.randomUUID(), Instant.EPOCH);
        assertThat(export.headers()).containsExactly("Nombre", "Membresía", "Asiste desde", "Miembro desde",
                "Bautismo", "Correo", "Barrio", "Ocupación", "Sede");
        assertThat(export.row(ana, true)).containsExactly("Ana Prueba", shown, "2020-03-01", "2020-03-01", said,
                "ana@ejemplo.test", "San Nicolás", "Docente", "");
    }
}

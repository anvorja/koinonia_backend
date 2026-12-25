package com.koinonia.people.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.people.model.PeopleException;
import com.koinonia.people.model.PeopleSheet;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.function.Consumer;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class ExcelPeopleSheetReaderTest {
    private final ExcelPeopleSheetReader reader = new ExcelPeopleSheetReader();

    @Test
    void itReadsTheSheetOfPeopleAsAPersonSeesIt() throws IOException {
        final PeopleSheet sheet = reader.read(file(book -> {
            book.createSheet("Guía").createRow(0).createCell(0).setCellValue("Lee esto");
            final Row header = book.createSheet("Personas").createRow(0);
            header.createCell(0).setCellValue(" nombres ");
            header.createCell(1).setCellValue("fecha_nacimiento");
            header.createCell(2).setCellValue("id_origen");
            header.createCell(3).setCellValue("correo");
            header.createCell(4).setCellValue("");
            final Row row = book.getSheet("Personas").createRow(3);
            final CellStyle date = book.createCellStyle();
            date.setDataFormat(book.createDataFormat().getFormat("dd/mm/yyyy"));
            row.createCell(0).setCellValue("Ana ");
            row.createCell(1).setCellValue(LocalDate.of(1990, 5, 14));
            row.getCell(1).setCellStyle(date);
            row.createCell(2).setCellValue(1001);
            row.createCell(3).setCellFormula("1+1");
            row.createCell(4).setCellValue("sin título");
            row.createCell(9).setCellValue("fuera");
            book.getSheet("Personas").createRow(4).createCell(0).setCellValue("  ");
        }));
        assertThat(sheet.headers()).containsExactly("nombres", "fecha_nacimiento", "id_origen", "correo");
        assertThat(sheet.rows()).singleElement().satisfies(row -> {
            assertThat(row.number()).isEqualTo(4);
            assertThat(row.cells()).containsEntry("nombres", "Ana").containsEntry("fecha_nacimiento", "1990-05-14")
                    .containsEntry("id_origen", "1001").hasSize(3);
            assertThat(row.unreadable()).containsExactly("correo");
        });
    }

    @Test
    void anotherNameOfTheSheetWorksAndAnEmptyOneHasNobody() throws IOException {
        assertThat(reader.read(file(book -> book.createSheet("Hoja1"))).headers()).isEmpty();
    }

    @Test
    void whatIsNotAWorkbookIsExplained() {
        assertThatThrownBy(() -> reader.read("nombres;apellidos".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(PeopleException.class).hasMessageContaining(".xlsx");
        assertThatThrownBy(() -> reader.read(new byte[0])).isInstanceOf(PeopleException.class);
    }

    private static byte[] file(Consumer<XSSFWorkbook> content) throws IOException {
        try (XSSFWorkbook book = new XSSFWorkbook(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            content.accept(book);
            book.write(bytes);
            return bytes.toByteArray();
        }
    }
}

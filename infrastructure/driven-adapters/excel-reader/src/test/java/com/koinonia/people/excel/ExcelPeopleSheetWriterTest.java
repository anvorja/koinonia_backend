package com.koinonia.people.excel;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class ExcelPeopleSheetWriterTest {
    @Test
    void whatAPersonTypedNeverBecomesAFormula() throws IOException {
        final byte[] file = new ExcelPeopleSheetWriter().write(List.of("Nombre", "Ocupación"),
                List.of(List.of("Ana", "=HYPERLINK(\"http://malo.test\")"), List.of("Luis", "")));
        try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            final Cell typed = book.getSheet("Personas").getRow(1).getCell(1);
            assertThat(typed.getCellType()).isEqualTo(CellType.STRING);
            assertThat(typed.getStringCellValue()).startsWith("=HYPERLINK");
            assertThat(typed.getCellStyle().getQuotePrefixed()).isTrue();
            assertThat(book.getSheet("Personas").getLastRowNum()).isEqualTo(2);
        }
    }
}

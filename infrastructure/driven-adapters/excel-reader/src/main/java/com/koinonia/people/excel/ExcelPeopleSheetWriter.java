package com.koinonia.people.excel;

import com.koinonia.people.model.gateways.PeopleSheetWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

@Component
class ExcelPeopleSheetWriter implements PeopleSheetWriter {
    private static final int WIDTH = 28 * 256;

    @Override
    public byte[] write(List<String> headers, List<List<String>> rows) {
        try (XSSFWorkbook book = new XSSFWorkbook(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            final CellStyle text = book.createCellStyle();
            // It stays a text even after someone edits the cell or saves the file in another format.
            text.setQuotePrefixed(true);
            final Sheet sheet = book.createSheet("Personas");
            sheet.createFreezePane(0, 1);
            write(sheet.createRow(0), headers, text);
            for (final List<String> row : rows) {
                write(sheet.createRow(sheet.getLastRowNum() + 1), row, text);
            }
            for (int column = 0; column < headers.size(); column++) {
                sheet.setColumnWidth(column, WIDTH);
            }
            book.write(bytes);
            return bytes.toByteArray();
        } catch (IOException impossible) {
            throw new UncheckedIOException(impossible);
        }
    }

    private static void write(Row row, List<String> values, CellStyle style) {
        for (int column = 0; column < values.size(); column++) {
            final Cell cell = row.createCell(column);
            cell.setCellValue(values.get(column));
            cell.setCellStyle(style);
        }
    }
}

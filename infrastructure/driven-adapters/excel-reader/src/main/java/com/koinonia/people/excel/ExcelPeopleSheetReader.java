package com.koinonia.people.excel;

import com.koinonia.people.model.PeopleException;
import com.koinonia.people.model.PeopleSheet;
import com.koinonia.people.model.SheetRow;
import com.koinonia.people.model.gateways.PeopleSheetReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.NumberToTextConverter;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

/** Reads the values of an .xlsx file. It never runs formulas nor macros. */
@Component
class ExcelPeopleSheetReader implements PeopleSheetReader {
    private static final String SHEET = "Personas";
    private static final int MAX_COLUMNS = 60;
    /** A small file can hide a huge one inside; POI also rejects suspicious compression by itself. */
    private static final long MAX_UNZIPPED = 20L * 1024 * 1024;

    static {
        ZipSecureFile.setMaxEntrySize(MAX_UNZIPPED);
    }

    private final DataFormatter formatter = new DataFormatter();

    @Override
    public PeopleSheet read(byte[] content) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(content))) {
            final Sheet named = workbook.getSheet(SHEET);
            return read(named == null ? workbook.getSheetAt(0) : named);
        } catch (IOException | RuntimeException unreadable) {
            throw PeopleException.invalid(
                    "No pudimos leer el archivo. "
                            + "Guárdalo como libro de Excel (.xlsx), sin clave, e inténtalo de nuevo.");
        }
    }

    private PeopleSheet read(Sheet sheet) {
        final Map<Integer, String> headers = new LinkedHashMap<>();
        final Row first = sheet.getRow(0);
        if (first != null) {
            for (final Cell cell : first) {
                final String header = formatter.formatCellValue(cell).strip();
                if (!header.isEmpty() && headers.size() < MAX_COLUMNS) {
                    headers.put(cell.getColumnIndex(), header);
                }
            }
        }
        final List<SheetRow> rows = new ArrayList<>();
        for (final Row row : sheet) {
            // One more than allowed is enough to reject the file.
            if (row.getRowNum() > 0 && rows.size() <= PeopleSheet.MAX_ROWS) {
                final SheetRow read = read(row, headers);
                if (!read.cells().isEmpty() || !read.unreadable().isEmpty()) {
                    rows.add(read);
                }
            }
        }
        return new PeopleSheet(List.copyOf(headers.values()), rows);
    }

    private SheetRow read(Row row, Map<Integer, String> headers) {
        final Map<String, String> cells = new LinkedHashMap<>();
        final Set<String> unreadable = new HashSet<>();
        for (final Cell cell : row) {
            final String header = headers.get(cell.getColumnIndex());
            if (header != null) {
                switch (cell.getCellType()) {
                    case STRING, BOOLEAN -> put(cells, header, formatter.formatCellValue(cell));
                    case NUMERIC -> put(cells, header, DateUtil.isCellDateFormatted(cell)
                            ? cell.getLocalDateTimeCellValue().toLocalDate().toString()
                            : NumberToTextConverter.toText(cell.getNumericCellValue()));
                    case FORMULA, ERROR -> unreadable.add(header);
                    default -> { }
                }
            }
        }
        return new SheetRow(row.getRowNum() + 1, cells, unreadable);
    }

    private static void put(Map<String, String> cells, String header, String value) {
        if (!value.isBlank()) {
            cells.put(header, value.strip());
        }
    }
}

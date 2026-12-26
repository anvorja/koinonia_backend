package com.koinonia.people.persistence;

import com.koinonia.people.model.Membership;
import com.koinonia.people.model.RecordExport;
import com.koinonia.people.model.gateways.ExportRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcExportRepository implements ExportRepository {
    private final JdbcClient jdbc;

    JdbcExportRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** One statement, so there is never an export without its people. */
    @Override
    public void add(RecordExport export) {
        jdbc.sql("""
                        WITH export AS (
                            INSERT INTO people.record_export (id, reason, memberships, fields, left_out, exported_by,
                                                              exported_at)
                            VALUES (:id, :reason, :memberships, :fields, :leftOut, :by, :at) RETURNING id)
                        INSERT INTO people.record_export_person (export_id, record_id)
                        SELECT export.id, person FROM export, unnest(:people::uuid[]) AS person
                        """)
                .param("id", export.id()).param("reason", export.reason())
                .param("memberships", names(export.memberships())).param("fields", names(export.fields()))
                .param("leftOut", export.leftOut()).param("by", export.exportedBy())
                .param("at", export.exportedAt().atOffset(ZoneOffset.UTC))
                .param("people", export.people().stream().map(UUID::toString).toArray(String[]::new)).update();
    }

    @Override
    public List<RecordExport> findLatest(int limit) {
        return jdbc.sql("""
                        SELECT e.*, ARRAY(SELECT p.record_id FROM people.record_export_person p
                                          WHERE p.export_id = e.id) AS people
                        FROM people.record_export e ORDER BY exported_at DESC, id LIMIT :limit
                        """)
                .param("limit", limit)
                .query((row, index) -> new RecordExport(row.getObject("id", UUID.class), row.getString("reason"),
                        values(row, "memberships", Membership::valueOf),
                        values(row, "fields", RecordExport.Field::valueOf),
                        List.of((UUID[]) row.getArray("people").getArray()), row.getInt("left_out"),
                        row.getObject("exported_by", UUID.class),
                        row.getObject("exported_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    private static String[] names(Collection<? extends Enum<?>> values) {
        return values.stream().map(Enum::name).toArray(String[]::new);
    }

    /** In the order of the enum. */
    private static <T extends Comparable<T>> Set<T> values(ResultSet row, String column, Function<String, T> read)
            throws SQLException {
        return Arrays.stream((String[]) row.getArray(column).getArray()).map(read)
                .collect(Collectors.toCollection(TreeSet::new));
    }
}

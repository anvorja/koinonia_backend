package com.koinonia.people.persistence;

import com.koinonia.people.model.DataRequest;
import com.koinonia.people.model.gateways.DataRequestRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcDataRequestRepository implements DataRequestRepository {
    private static final String SELECT = "SELECT id, account_id, kind, message, created_at, status, answer, "
            + "resolved_at FROM people.data_request";

    private final JdbcClient jdbc;

    JdbcDataRequestRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<DataRequest> findByAccount(UUID accountId, int limit) {
        return jdbc.sql(SELECT + " WHERE account_id = :account ORDER BY created_at DESC, id LIMIT :limit")
                .param("account", accountId).param("limit", limit)
                .query(JdbcDataRequestRepository::toRequest).list();
    }

    @Override
    public List<DataRequest> findOpen(int limit) {
        return jdbc.sql(SELECT + " WHERE status = 'OPEN' ORDER BY created_at, id LIMIT :limit")
                .param("limit", limit).query(JdbcDataRequestRepository::toRequest).list();
    }

    @Override
    public Optional<DataRequest> findById(UUID id) {
        return jdbc.sql(SELECT + " WHERE id = :id").param("id", id).query(JdbcDataRequestRepository::toRequest)
                .optional();
    }

    @Override
    public void add(DataRequest request) {
        jdbc.sql("""
                        INSERT INTO people.data_request (id, account_id, kind, message, status, created_at)
                        VALUES (:id, :account, :kind, :message, :status, :at)
                        """)
                .param("id", request.id())
                .param("account", request.accountId())
                .param("kind", request.kind().name())
                .param("message", request.message())
                .param("status", request.status().name())
                .param("at", request.createdAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public boolean resolve(DataRequest request, UUID resolvedBy) {
        return jdbc.sql("""
                        UPDATE people.data_request
                        SET status = :status, answer = :answer, resolved_by = :by, resolved_at = :at
                        WHERE id = :id AND status = 'OPEN'
                        """)
                .param("status", request.status().name())
                .param("answer", request.answer())
                .param("by", resolvedBy)
                .param("at", request.resolvedAt().atOffset(ZoneOffset.UTC))
                .param("id", request.id())
                .update() == 1;
    }

    private static DataRequest toRequest(ResultSet row, int index) throws SQLException {
        final OffsetDateTime resolvedAt = row.getObject("resolved_at", OffsetDateTime.class);
        return new DataRequest(row.getObject("id", UUID.class), row.getObject("account_id", UUID.class),
                DataRequest.Kind.valueOf(row.getString("kind")), row.getString("message"),
                row.getObject("created_at", OffsetDateTime.class).toInstant(),
                DataRequest.Status.valueOf(row.getString("status")), row.getString("answer"),
                resolvedAt == null ? null : resolvedAt.toInstant());
    }
}

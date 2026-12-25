package com.koinonia.access.persistence;

import com.koinonia.access.model.Scope;
import com.koinonia.access.model.ScopeException;
import com.koinonia.access.model.ScopeKind;
import com.koinonia.access.model.gateways.ScopeRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcScopeRepository implements ScopeRepository {
    private final JdbcClient jdbc;

    JdbcScopeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Scope> findAll() {
        return jdbc.sql("SELECT id, kind, name FROM access.scope WHERE closed_at IS NULL ORDER BY lower(name), id")
                .query(JdbcScopeRepository::toScope).list();
    }

    @Override
    public List<Scope> findAll(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT id, kind, name FROM access.scope WHERE id IN (:ids) AND closed_at IS NULL")
                .param("ids", ids).query(JdbcScopeRepository::toScope).list();
    }

    @Override
    public void save(Scope scope, UUID createdBy, Instant when) {
        try {
            jdbc.sql("""
                            INSERT INTO access.scope (id, kind, name, created_by, created_at)
                            VALUES (:id, :kind, :name, :createdBy, :createdAt)
                            """)
                    .param("id", scope.id())
                    .param("kind", scope.kind().name())
                    .param("name", scope.name())
                    .param("createdBy", createdBy)
                    .param("createdAt", when.atOffset(ZoneOffset.UTC))
                    .update();
        } catch (DuplicateKeyException duplicate) {
            throw ScopeException.nameTaken();
        }
    }

    @Override
    public void rename(UUID id, String name) {
        try {
            jdbc.sql("UPDATE access.scope SET name = :name WHERE id = :id AND closed_at IS NULL")
                    .param("name", name).param("id", id).update();
        } catch (DuplicateKeyException duplicate) {
            throw ScopeException.nameTaken();
        }
    }

    @Override
    public void close(UUID id, UUID closedBy, Instant when) {
        jdbc.sql("UPDATE access.scope SET closed_by = :by, closed_at = :when WHERE id = :id AND closed_at IS NULL")
                .param("by", closedBy).param("when", when.atOffset(ZoneOffset.UTC)).param("id", id).update();
    }

    private static Scope toScope(ResultSet row, int index) throws SQLException {
        return new Scope(row.getObject("id", UUID.class), ScopeKind.valueOf(row.getString("kind")),
                row.getString("name"));
    }
}

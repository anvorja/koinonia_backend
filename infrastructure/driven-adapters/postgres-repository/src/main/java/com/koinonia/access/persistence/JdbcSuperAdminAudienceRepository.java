package com.koinonia.access.persistence;

import com.koinonia.access.model.Role;
import com.koinonia.access.model.SuperAdminAudience;
import com.koinonia.access.model.gateways.SuperAdminAudienceRepository;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSuperAdminAudienceRepository implements SuperAdminAudienceRepository {
    private final JdbcClient jdbc;

    JdbcSuperAdminAudienceRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public SuperAdminAudience find() {
        final Set<Role> roles = jdbc.sql("SELECT role FROM access.super_admin_viewer WHERE role IS NOT NULL")
                .query(String.class).list().stream().map(Role::valueOf).collect(Collectors.toSet());
        return new SuperAdminAudience(roles, new HashSet<>(jdbc
                .sql("SELECT account_id FROM access.super_admin_viewer WHERE account_id IS NOT NULL")
                .query(UUID.class).list()));
    }

    @Override
    public void save(SuperAdminAudience audience, UUID changedBy, Instant when) {
        jdbc.sql("DELETE FROM access.super_admin_viewer").update();
        audience.roles().forEach(role -> add(role.name(), null, changedBy, when));
        audience.people().forEach(person -> add(null, person, changedBy, when));
    }

    private void add(String role, UUID person, UUID addedBy, Instant when) {
        jdbc.sql("""
                        INSERT INTO access.super_admin_viewer (role, account_id, added_by, added_at)
                        VALUES (:role, :person::uuid, :addedBy, :addedAt)
                        """)
                .param("role", role).param("person", person).param("addedBy", addedBy)
                .param("addedAt", when.atOffset(ZoneOffset.UTC)).update();
    }
}

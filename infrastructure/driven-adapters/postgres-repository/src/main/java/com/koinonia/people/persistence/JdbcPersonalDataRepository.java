package com.koinonia.people.persistence;

import com.koinonia.people.model.PersonalData;
import com.koinonia.people.model.gateways.PersonalDataRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPersonalDataRepository implements PersonalDataRepository {
    private final JdbcClient jdbc;

    JdbcPersonalDataRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<PersonalData> find(UUID accountId) {
        return jdbc.sql("SELECT phone, neighborhood, about, birth_date, address FROM people.personal_data "
                        + "WHERE account_id = :account")
                .param("account", accountId)
                .query((row, index) -> data(row))
                .optional();
    }

    @Override
    public Map<UUID, PersonalData> findAll(Collection<UUID> accountIds) {
        final Map<UUID, PersonalData> found = new HashMap<>();
        jdbc.sql("SELECT account_id, phone, neighborhood, about, birth_date, address FROM people.personal_data "
                        + "WHERE account_id = ANY (:accounts)")
                .param("accounts", accountIds.toArray(UUID[]::new))
                .query((row, index) -> found.put(row.getObject("account_id", UUID.class), data(row))).list();
        return found;
    }

    private static PersonalData data(ResultSet row) throws SQLException {
        return new PersonalData(row.getString("phone"), row.getString("neighborhood"), row.getString("about"),
                row.getObject("birth_date", LocalDate.class), row.getString("address"));
    }

    @Override
    public Map<UUID, String> findNeighborhoods(Collection<UUID> accountIds) {
        final Map<UUID, String> found = new HashMap<>();
        if (!accountIds.isEmpty()) {
            jdbc.sql("SELECT account_id, neighborhood FROM people.personal_data "
                            + "WHERE account_id IN (:accounts) AND neighborhood IS NOT NULL")
                    .param("accounts", accountIds).query(row -> {
                        found.put(row.getObject("account_id", UUID.class), row.getString("neighborhood"));
                    });
        }
        return found;
    }

    @Override
    public void save(UUID accountId, PersonalData data, Instant when) {
        jdbc.sql("""
                        INSERT INTO people.personal_data (account_id, phone, neighborhood, about, birth_date,
                                                          address, updated_at)
                        VALUES (:account, :phone, :neighborhood, :about, :birthDate, :address, :at)
                        ON CONFLICT (account_id) DO UPDATE SET phone = excluded.phone,
                            neighborhood = excluded.neighborhood, about = excluded.about,
                            birth_date = excluded.birth_date, address = excluded.address,
                            updated_at = excluded.updated_at
                        """)
                .param("account", accountId)
                .param("phone", data.phone())
                .param("neighborhood", data.neighborhood())
                .param("about", data.about())
                .param("birthDate", data.birthDate(), Types.DATE)
                .param("address", data.address(), Types.VARCHAR)
                .param("at", when.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public void delete(UUID accountId) {
        jdbc.sql("DELETE FROM people.personal_data WHERE account_id = :account").param("account", accountId)
                .update();
    }
}

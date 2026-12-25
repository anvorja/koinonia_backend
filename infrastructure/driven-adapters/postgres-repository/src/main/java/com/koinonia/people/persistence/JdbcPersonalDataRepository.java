package com.koinonia.people.persistence;

import com.koinonia.people.model.PersonalData;
import com.koinonia.people.model.gateways.PersonalDataRepository;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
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
        return jdbc.sql("SELECT phone, neighborhood, about, birth_date FROM people.personal_data "
                        + "WHERE account_id = :account")
                .param("account", accountId)
                .query((row, index) -> new PersonalData(row.getString("phone"), row.getString("neighborhood"),
                        row.getString("about"), row.getObject("birth_date", LocalDate.class)))
                .optional();
    }

    @Override
    public void save(UUID accountId, PersonalData data, Instant when) {
        jdbc.sql("""
                        INSERT INTO people.personal_data (account_id, phone, neighborhood, about, birth_date,
                                                          updated_at)
                        VALUES (:account, :phone, :neighborhood, :about, :birthDate, :at)
                        ON CONFLICT (account_id) DO UPDATE SET phone = excluded.phone,
                            neighborhood = excluded.neighborhood, about = excluded.about,
                            birth_date = excluded.birth_date, updated_at = excluded.updated_at
                        """)
                .param("account", accountId)
                .param("phone", data.phone())
                .param("neighborhood", data.neighborhood())
                .param("about", data.about())
                .param("birthDate", data.birthDate(), Types.DATE)
                .param("at", when.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public void delete(UUID accountId) {
        jdbc.sql("DELETE FROM people.personal_data WHERE account_id = :account").param("account", accountId)
                .update();
    }
}

package com.koinonia.planner.persistence;

import com.koinonia.planner.model.HomeCall;
import com.koinonia.planner.model.gateways.HomeCallRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcHomeCallRepository implements HomeCallRepository {
    private final JdbcClient jdbc;

    JdbcHomeCallRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<HomeCall> findOpen(LocalDate today) {
        return jdbc.sql("SELECT * FROM planner.home_call WHERE last_day >= :today ORDER BY created_at DESC, id")
                .param("today", today).query((row, index) -> new HomeCall(row.getObject("id", UUID.class),
                        row.getString("area"), row.getObject("created_by", UUID.class),
                        row.getObject("created_at", OffsetDateTime.class).toInstant(),
                        row.getObject("last_day", LocalDate.class))).list();
    }

    @Override
    public void save(HomeCall call) {
        jdbc.sql("""
                INSERT INTO planner.home_call (id, area, created_by, created_at, last_day)
                VALUES (:id, :area, :by, :at, :last)
                ON CONFLICT (area) DO UPDATE SET created_by = :by, created_at = :at, last_day = :last""")
                .param("id", call.id()).param("area", call.area()).param("by", call.by())
                .param("at", call.when().atOffset(ZoneOffset.UTC)).param("last", call.lastDay()).update();
    }

    @Override
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM planner.home_call WHERE id = :id").param("id", id).update();
    }

    @Override
    public int deleteBefore(LocalDate day) {
        return jdbc.sql("DELETE FROM planner.home_call WHERE last_day < :day").param("day", day).update();
    }
}

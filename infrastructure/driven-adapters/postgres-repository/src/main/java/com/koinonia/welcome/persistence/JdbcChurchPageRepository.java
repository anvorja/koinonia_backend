package com.koinonia.welcome.persistence;

import com.koinonia.welcome.model.ChurchPage;
import com.koinonia.welcome.model.ChurchText;
import com.koinonia.welcome.model.ChurchTopic;
import com.koinonia.welcome.model.OfficeClosure;
import com.koinonia.welcome.model.OfficeHour;
import com.koinonia.welcome.model.OfficeWeek;
import com.koinonia.welcome.model.gateways.ChurchPageRepository;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcChurchPageRepository implements ChurchPageRepository {
    private final JdbcClient jdbc;

    JdbcChurchPageRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public ChurchPage find(LocalDate today) {
        final Map<ChurchTopic, ChurchText> texts = jdbc.sql("""
                        SELECT topic, body, version, changed_at FROM welcome.church_text
                        """)
                .query((row, index) -> new ChurchText(ChurchTopic.valueOf(row.getString("topic")),
                        row.getString("body"), row.getInt("version"),
                        row.getObject("changed_at", OffsetDateTime.class).toInstant()))
                .list().stream().collect(Collectors.toMap(ChurchText::topic, Function.identity()));
        final List<OfficeHour> hours = jdbc.sql("SELECT day, opens, closes FROM welcome.office_hour")
                .query((row, index) -> new OfficeHour(DayOfWeek.of(row.getInt("day")),
                        row.getObject("opens", LocalTime.class), row.getObject("closes", LocalTime.class))).list();
        final List<OfficeClosure> closures = jdbc.sql("""
                        SELECT id, starts_on, ends_on, reason FROM welcome.office_closure
                        WHERE ends_on >= :today ORDER BY starts_on, ends_on, id
                        """).param("today", today)
                .query((row, index) -> new OfficeClosure(row.getObject("id", UUID.class),
                        row.getObject("starts_on", LocalDate.class), row.getObject("ends_on", LocalDate.class),
                        row.getString("reason"))).list();
        return new ChurchPage(Arrays.stream(ChurchTopic.values())
                .map(topic -> texts.getOrDefault(topic, ChurchText.none(topic))).toList(), new OfficeWeek(hours),
                closures);
    }

    @Override
    public boolean save(ChurchText text, UUID by) {
        return jdbc.sql(text.version() == 1 ? """
                        INSERT INTO welcome.church_text (topic, body, version, changed_by, changed_at)
                        VALUES (:topic, :body, :version, :by, :when) ON CONFLICT DO NOTHING
                        """ : """
                        UPDATE welcome.church_text SET body = :body, version = :version, changed_by = :by,
                            changed_at = :when
                        WHERE topic = :topic AND version = :version - 1
                        """)
                .param("topic", text.topic().name()).param("body", text.body()).param("version", text.version())
                .param("by", by).param("when", utc(text.changedAt())).update() == 1;
    }

    @Override
    public void save(OfficeWeek week) {
        // One at a time: two mixed weeks would be a week that nobody wrote.
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtext('welcome.office_hour'))").query((row, index) -> 1).single();
        jdbc.sql("DELETE FROM welcome.office_hour").update();
        week.hours().forEach(each -> jdbc.sql("""
                        INSERT INTO welcome.office_hour (day, opens, closes) VALUES (:day, :opens, :closes)
                        """)
                .param("day", each.day().getValue()).param("opens", each.opens()).param("closes", each.closes())
                .update());
    }

    @Override
    public void save(OfficeClosure closure) {
        jdbc.sql("""
                        INSERT INTO welcome.office_closure (id, starts_on, ends_on, reason)
                        VALUES (:id, :from, :to, :reason)
                        ON CONFLICT (id) DO UPDATE SET starts_on = excluded.starts_on, ends_on = excluded.ends_on,
                            reason = excluded.reason
                        """)
                .param("id", closure.id()).param("from", closure.from()).param("to", closure.to())
                .param("reason", closure.reason()).update();
    }

    @Override
    public boolean deleteClosure(UUID id) {
        return jdbc.sql("DELETE FROM welcome.office_closure WHERE id = :id").param("id", id).update() == 1;
    }

    @Override
    public void keepHistory(String what, String detail, UUID by, Instant when) {
        jdbc.sql("""
                        INSERT INTO welcome.church_change (what, detail, changed_by, changed_at)
                        VALUES (:what, :detail, :by, :when)
                        """)
                .param("what", what).param("detail", detail).param("by", by).param("when", utc(when)).update();
    }

    private static OffsetDateTime utc(Instant when) {
        return when.atOffset(ZoneOffset.UTC);
    }
}

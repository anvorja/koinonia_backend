package com.koinonia.assistant.persistence;

import com.koinonia.assistant.model.Answer;
import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.Tally;
import com.koinonia.assistant.model.TrialTurn;
import com.koinonia.assistant.model.gateways.TrialRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcTrialRepository implements TrialRepository {
    private static final String ID = "id";
    private static final String AT = "at";
    private static final String REVIEW = "review";
    private static final String NOTE = "note";
    private static final String TRIALS = """
            SELECT t.id, t.started_at, t.ended_at, coalesce(sum(u.cost), 0)::bigint AS cost,
                   coalesce(sum(u.company_ms), 0)::bigint AS company_ms,
                   count(*) FILTER (WHERE u.review <> 'PENDING') AS reviewed,
                   count(*) FILTER (WHERE u.review = 'WRONG') AS wrong,
                   ARRAY(SELECT c || '=' || count(*) FROM assistant.trial_turn v, unnest(v.counted) c
                         WHERE v.trial_id = t.id GROUP BY c) AS totals
            FROM assistant.trial t LEFT JOIN assistant.trial_turn u ON u.trial_id = t.id
            """;

    private final JdbcClient jdbc;

    JdbcTrialRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<UUID> findOpen(Instant start) {
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtext('assistant.trial'))").query((row, number) -> true).list();
        return jdbc.sql("SELECT id FROM assistant.trial WHERE ended_at IS NULL AND started_at >= :at "
                + "ORDER BY started_at DESC LIMIT 1").param(AT, Rows.at(start)).query(UUID.class).optional();
    }

    @Override
    public void start(UUID id, Instant at) {
        jdbc.sql("INSERT INTO assistant.trial (id, started_at) VALUES (:id, :at)").param(ID, id)
                .param(AT, Rows.at(at)).update();
    }

    @Override
    public void end(Instant at) {
        jdbc.sql("UPDATE assistant.trial SET ended_at = greatest(started_at, :at) WHERE ended_at IS NULL")
                .param(AT, Rows.at(at)).update();
    }

    @Override
    public void add(UUID trial, TrialTurn turn) {
        jdbc.sql("""
                INSERT INTO assistant.trial_turn (id, trial_id, asked_at, question, kind, answer, source, counted,
                    company_ms, model, cost)
                VALUES (:id, :trial, :at, :question, :kind, :answer, :source, string_to_array(:counted, ','),
                    :company, :model, :cost)""").param(ID, turn.id()).param("trial", trial)
                .param(AT, Rows.at(turn.askedAt())).param("question", turn.question())
                .param("kind", name(turn.kind())).param("answer", turn.answer()).param("source", turn.source())
                .param("counted", String.join(",", turn.counted().stream().map(Tally::name).toList()))
                .param("company", turn.company().toMillis()).param("model", name(turn.model()))
                .param("cost", turn.cost()).update();
    }

    @Override
    public List<Trial> findLast(int most) {
        return jdbc.sql(TRIALS + "GROUP BY t.id ORDER BY t.started_at DESC LIMIT :most").param("most", most)
                .query((row, number) -> trial(row)).list();
    }

    @Override
    public Optional<Trial> find(UUID id) {
        return jdbc.sql(TRIALS + "WHERE t.id = :id GROUP BY t.id").param(ID, id)
                .query((row, number) -> trial(row)).optional();
    }

    @Override
    public List<TrialTurn> turns(UUID trial, int most) {
        return jdbc.sql("SELECT * FROM assistant.trial_turn WHERE trial_id = :id "
                        + "ORDER BY asked_at DESC, id LIMIT :most")
                .param(ID, trial).param("most", most).query((row, number) -> new TrialTurn(
                        row.getObject(ID, UUID.class), row.getTimestamp("asked_at").toInstant(),
                        row.getString("question"), named(row.getString("kind"), Answer.Kind::valueOf),
                        row.getString("answer"), row.getString("source"),
                        Arrays.stream((String[]) row.getArray("counted").getArray()).map(Tally::valueOf).toList(),
                        Duration.ofMillis(row.getLong("company_ms")),
                        named(row.getString("model"), AssistantModel::valueOf), row.getLong("cost"),
                        TrialTurn.Review.valueOf(row.getString(REVIEW)), row.getString(NOTE))).list();
    }

    @Override
    public boolean review(UUID turn, TrialTurn.Review review, String note) {
        return jdbc.sql("UPDATE assistant.trial_turn SET review = :review, note = :note WHERE id = :id")
                .param(REVIEW, review.name()).param(NOTE, note).param(ID, turn).update() == 1;
    }

    @Override
    public boolean delete(UUID id) {
        return jdbc.sql("DELETE FROM assistant.trial WHERE id = :id").param(ID, id).update() == 1;
    }

    private static Trial trial(ResultSet row) throws SQLException {
        final Map<Tally, Long> totals = new EnumMap<>(Tally.class);
        for (final String each : (String[]) row.getArray("totals").getArray()) {
            final int equal = each.indexOf('=');
            totals.put(Tally.valueOf(each.substring(0, equal)), Long.valueOf(each.substring(equal + 1)));
        }
        if (row.getLong("company_ms") > 0) {
            totals.put(Tally.COMPANY_TIME, row.getLong("company_ms"));
        }
        final Timestamp ended = row.getTimestamp("ended_at");
        return new Trial(row.getObject(ID, UUID.class), row.getTimestamp("started_at").toInstant(),
                ended == null ? null : ended.toInstant(), totals, row.getLong("cost"), row.getInt("reviewed"),
                row.getInt("wrong"));
    }

    private static String name(Enum<?> value) {
        return value == null ? null : value.name();
    }

    private static <T> T named(String name, Function<String, T> read) {
        return name == null ? null : read.apply(name);
    }
}

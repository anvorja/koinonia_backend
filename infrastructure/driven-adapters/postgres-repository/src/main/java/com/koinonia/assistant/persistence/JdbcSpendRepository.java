package com.koinonia.assistant.persistence;

import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.Reply;
import com.koinonia.assistant.model.gateways.SpendRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSpendRepository implements SpendRepository {
    private static final String COST = "cost";

    private final JdbcClient jdbc;

    JdbcSpendRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long since(Instant start) {
        return jdbc.sql("SELECT coalesce(sum(cost), 0)::bigint FROM assistant.spend WHERE asked_at >= :start")
                .param("start", Rows.at(start)).query(Long.class).single();
    }

    @Override
    public void reserve(UUID id, AssistantModel model, long cost, Instant at) {
        jdbc.sql("INSERT INTO assistant.spend (id, asked_at, model, outcome, cost) "
                        + "VALUES (:id, :at, :model, 'WAITING', :cost)")
                .param("id", id).param("at", Rows.at(at)).param("model", model.name()).param(COST, cost).update();
    }

    @Override
    public void settle(UUID id, Reply reply, long cost) {
        jdbc.sql("UPDATE assistant.spend SET outcome = :outcome, read = :read, written = :written, cost = :cost "
                        + "WHERE id = :id")
                .param("id", id).param("outcome", reply.outcome().name()).param("read", reply.tokens().read())
                .param("written", reply.tokens().written()).param(COST, cost).update();
    }

    @Override
    public List<Day> daily(Instant since) {
        return jdbc.sql("""
                SELECT (asked_at AT TIME ZONE 'America/Bogota')::date AS day, model, count(*) AS questions,
                       count(*) FILTER (WHERE outcome <> 'ANSWERED') AS useless, sum(read)::bigint AS read,
                       sum(written)::bigint AS written, sum(cost)::bigint AS cost
                FROM assistant.spend WHERE asked_at >= :since GROUP BY 1, 2 ORDER BY 1 DESC, 2""")
                .param("since", Rows.at(since))
                .query((row, number) -> new Day(row.getObject("day", LocalDate.class),
                        AssistantModel.valueOf(row.getString("model")), row.getInt("questions"),
                        row.getInt("useless"), row.getLong("read"), row.getLong("written"), row.getLong(COST)))
                .list();
    }
}

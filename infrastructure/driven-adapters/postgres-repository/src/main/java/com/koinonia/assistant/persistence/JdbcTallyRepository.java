package com.koinonia.assistant.persistence;

import com.koinonia.assistant.model.Tally;
import com.koinonia.assistant.model.gateways.TallyRepository;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcTallyRepository implements TallyRepository {
    private static final String AMOUNT = "amount";

    private final JdbcClient jdbc;

    JdbcTallyRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void add(LocalDate day, Tally what, long amount) {
        jdbc.sql("INSERT INTO assistant.tally AS t (day, what, amount) VALUES (:day, :what, :amount) "
                        + "ON CONFLICT (day, what) DO UPDATE SET amount = t.amount + excluded.amount")
                .param("day", day).param("what", what.name()).param(AMOUNT, amount).update();
    }

    @Override
    public List<Total> since(LocalDate day) {
        return jdbc.sql("SELECT day, what, amount FROM assistant.tally WHERE day > :day ORDER BY day DESC, what")
                .param("day", day).query((row, number) -> new Total(row.getObject("day", LocalDate.class),
                        Tally.valueOf(row.getString("what")), row.getLong(AMOUNT))).list();
    }
}

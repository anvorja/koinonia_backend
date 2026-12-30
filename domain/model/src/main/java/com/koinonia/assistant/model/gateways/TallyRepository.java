package com.koinonia.assistant.model.gateways;

import com.koinonia.assistant.model.Tally;
import java.time.LocalDate;
import java.util.List;

/** Totals of each day, without anyone in them. */
public interface TallyRepository {
    void add(LocalDate day, Tally what, long amount);

    List<Total> since(LocalDate day);

    record Total(LocalDate day, Tally what, long amount) {
    }
}

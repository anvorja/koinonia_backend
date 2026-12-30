package com.koinonia.planner.model.gateways;

import com.koinonia.planner.model.HomeCall;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface HomeCallRepository {
    /** The newest first. */
    List<HomeCall> findOpen(LocalDate today);

    /** Instead of the one that the same area had. */
    void save(HomeCall call);

    void delete(UUID id);

    int deleteBefore(LocalDate day);
}

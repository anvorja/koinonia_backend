package com.koinonia.welcome.model.gateways;

import com.koinonia.welcome.model.ChurchPage;
import com.koinonia.welcome.model.ChurchText;
import com.koinonia.welcome.model.OfficeClosure;
import com.koinonia.welcome.model.OfficeWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public interface ChurchPageRepository {
    /** @param today the closures that ended before are not returned */
    ChurchPage find(LocalDate today);

    /** False when someone changed it before. Version 1 is the first one. */
    boolean save(ChurchText text, UUID by);

    void save(OfficeWeek week);

    /** Writes a new one or changes the one that has its name. */
    void save(OfficeClosure closure);

    boolean deleteClosure(UUID id);

    /** What anyone could read, who wrote it and when. */
    void keepHistory(String what, String detail, UUID by, Instant when);
}

package com.koinonia.people.model.gateways;

import com.koinonia.people.model.RecordExport;
import java.util.List;

public interface ExportRepository {
    void add(RecordExport export);

    /** Newest first. */
    List<RecordExport> findLatest(int limit);
}

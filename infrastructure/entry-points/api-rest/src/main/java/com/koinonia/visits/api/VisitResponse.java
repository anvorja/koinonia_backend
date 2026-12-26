package com.koinonia.visits.api;

import com.koinonia.visits.model.VisitStatus;
import com.koinonia.visits.usecase.ManageVisitsUseCase;
import java.time.Instant;
import java.util.UUID;

/** Without the address, which is asked for apart. */
record VisitResponse(UUID id, String name, VisitStatus status, String visitor, Instant createdAt, int version) {
    static VisitResponse of(ManageVisitsUseCase.Waiting waiting) {
        return new VisitResponse(waiting.visit().id(), waiting.name(), waiting.visit().status(), waiting.visitor(),
                waiting.visit().createdAt(), waiting.visit().version());
    }
}

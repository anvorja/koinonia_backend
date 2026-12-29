package com.koinonia.assistant.model.gateways;

import com.koinonia.assistant.model.AssistantSettings;
import java.time.Instant;
import java.util.UUID;

public interface AssistantSettingsRepository {
    AssistantSettings find();

    /** Nobody else changes them, nor spends, until the current transaction ends. */
    AssistantSettings findForChange();

    /** Also writes who changed them. */
    void save(AssistantSettings settings, UUID by, Instant at);
}

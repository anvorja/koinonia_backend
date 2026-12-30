package com.koinonia.assistant.model.gateways;

import com.koinonia.assistant.model.AssistantModel;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Who put or removed the key of each company, and when. Never the key. */
public interface KeyChangeRepository {
    Map<AssistantModel, KeyChange> latest();

    /** @param ending last letters of the key, to tell it from another; {@code null} when it was removed */
    void add(AssistantModel model, String ending, UUID by, Instant at);

    record KeyChange(String ending, Instant at) {
    }
}

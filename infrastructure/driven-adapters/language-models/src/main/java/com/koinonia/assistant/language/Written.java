package com.koinonia.assistant.language;

import com.koinonia.assistant.model.Prompt;
import com.koinonia.assistant.model.Reply;
import com.koinonia.assistant.model.Tokens;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** What both companies are asked to write: one of the choices, and nothing that anyone will read. */
record Written(String choice) {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    static Reply read(String text, Prompt prompt, Tokens tokens) {
        try {
            final Written written = JSON.readValue(text == null ? "" : text, Written.class);
            return Reply.of(written == null ? null : written.choice, prompt.choices(), tokens);
        } catch (JacksonException unreadable) {
            return new Reply(Reply.Outcome.USELESS, null, tokens);
        }
    }
}

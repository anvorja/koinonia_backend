package com.koinonia.assistant.language;

import com.koinonia.assistant.model.Answer;
import com.koinonia.assistant.model.Reply;
import com.koinonia.assistant.model.Tokens;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** What both companies are asked to write. */
record Written(Boolean known, String answer, String source) {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final int LONGEST = 2000;

    /** What cannot be read is never shown. */
    static Reply read(String text, Tokens tokens) {
        try {
            final Written written = JSON.readValue(text == null ? "" : text, Written.class);
            if (Boolean.TRUE.equals(written.known) && written.answer != null && !written.answer.isBlank()
                    && written.answer.length() <= LONGEST) {
                return new Reply(Reply.Outcome.ANSWERED, new Answer(Answer.Kind.ANSWERED, written.answer.strip(),
                        written.source == null || written.source.isBlank() ? null : written.source.strip()), tokens);
            }
            if (Boolean.FALSE.equals(written.known)) {
                return new Reply(Reply.Outcome.ANSWERED, Answer.UNKNOWN, tokens);
            }
        } catch (JacksonException unreadable) {
            // The same answer as for what says nothing.
        }
        return new Reply(Reply.Outcome.USELESS, null, tokens);
    }
}

package com.koinonia.assistant.language;

import com.koinonia.assistant.model.Prompt;
import com.koinonia.assistant.model.Reply;
import java.util.Optional;

/** One of the companies that answer. */
interface Company {
    Reply ask(String model, Prompt prompt);

    default Optional<String> balance() {
        return Optional.empty();
    }
}

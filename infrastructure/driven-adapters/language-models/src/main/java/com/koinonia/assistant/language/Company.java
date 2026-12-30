package com.koinonia.assistant.language;

import com.koinonia.assistant.model.Prompt;
import com.koinonia.assistant.model.Reply;
import com.koinonia.assistant.model.gateways.LanguageModel;
import java.util.Optional;

/** One of the companies that answer. */
interface Company {
    Reply ask(String model, Prompt prompt);

    /** Something that is free and needs the key. */
    LanguageModel.Check check(String model);

    default Optional<String> balance() {
        return Optional.empty();
    }
}

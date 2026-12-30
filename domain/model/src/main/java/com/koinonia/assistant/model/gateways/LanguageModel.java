package com.koinonia.assistant.model.gateways;

import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.Prompt;
import com.koinonia.assistant.model.Reply;
import java.util.Optional;

/** The companies that answer. A question never fails: what goes wrong is in the reply. */
public interface LanguageModel {
    /** The most tokens of an answer, which is only a code. */
    int ANSWER_TOKENS = 250;

    /** Whether the server has the key of that company. */
    boolean isReady(AssistantModel model);

    Reply ask(AssistantModel model, Prompt prompt);

    /** What is left in the account of the church, as the company writes it. Empty when it does not say. */
    Optional<String> balance(AssistantModel model);

    /** Asks the company whether it knows that key. It costs nothing. */
    Check check(AssistantModel model, String key);

    /** From now on that key pays the questions. It is kept encrypted, and nobody can read it back. */
    void use(AssistantModel model, String key);

    void forget(AssistantModel model);

    enum Check {
        KNOWN,
        REFUSED,
        /** The company did not answer, so nothing is known about the key. */
        SILENT
    }
}

package com.koinonia.assistant.model.gateways;

import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.Prompt;
import com.koinonia.assistant.model.Reply;
import java.util.Optional;

/** The companies that answer. It never fails: what goes wrong is in the reply. */
public interface LanguageModel {
    /** The most tokens of an answer. */
    int ANSWER_TOKENS = 3000;

    /** Whether the server has the key of that company. */
    boolean isReady(AssistantModel model);

    Reply ask(AssistantModel model, Prompt prompt);

    /** What is left in the account of the church, as the company writes it. Empty when it does not say. */
    Optional<String> balance(AssistantModel model);
}

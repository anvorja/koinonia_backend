package com.koinonia.assistant.language;

import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.Prompt;
import com.koinonia.assistant.model.Reply;
import com.koinonia.assistant.model.gateways.LanguageModel;
import java.util.Map;
import java.util.Optional;

/** Only the companies whose key the server has. */
record Companies(Map<AssistantModel, Company> ready) implements LanguageModel {
    @Override
    public boolean isReady(AssistantModel model) {
        return ready.containsKey(model);
    }

    @Override
    public Reply ask(AssistantModel model, Prompt prompt) {
        return Optional.ofNullable(ready.get(model)).map(company -> company.ask(model.id(), prompt))
                .orElseGet(() -> Reply.without(Reply.Outcome.REFUSED));
    }

    @Override
    public Optional<String> balance(AssistantModel model) {
        return Optional.ofNullable(ready.get(model)).flatMap(Company::balance);
    }
}

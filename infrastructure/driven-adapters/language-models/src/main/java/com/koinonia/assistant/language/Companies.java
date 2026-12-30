package com.koinonia.assistant.language;

import com.koinonia.assistant.model.AssistantException;
import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.Prompt;
import com.koinonia.assistant.model.Reply;
import com.koinonia.assistant.model.gateways.LanguageModel;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.core.exception.SdkException;

/** Only the companies whose key the server has. The log never has a key. */
class Companies implements LanguageModel {
    private static final Logger LOG = LoggerFactory.getLogger(Companies.class);
    private static final Map<AssistantModel, String> NAMES = Map.of(
            AssistantModel.CLAUDE_HAIKU, "ANTHROPIC_API_KEY", AssistantModel.DEEPSEEK_FLASH, "DEEPSEEK_API_KEY");

    private final Vault vault;
    private final Map<AssistantModel, Function<String, Company>> makers;
    /** What was read of each one. Those that could not be read are not here, and are read again. */
    private final Map<AssistantModel, Optional<Company>> known = new EnumMap<>(AssistantModel.class);

    Companies(Vault vault, Map<AssistantModel, Function<String, Company>> makers) {
        this.vault = vault;
        this.makers = makers;
    }

    @Override
    public boolean isReady(AssistantModel model) {
        return company(model).isPresent();
    }

    @Override
    public Reply ask(AssistantModel model, Prompt prompt) {
        return company(model).map(company -> company.ask(model.id(), prompt))
                .orElseGet(() -> Reply.without(Reply.Outcome.REFUSED));
    }

    @Override
    public Optional<String> balance(AssistantModel model) {
        return company(model).flatMap(Company::balance);
    }

    @Override
    public Check check(AssistantModel model, String key) {
        return makers.get(model).apply(key).check(model.id());
    }

    @Override
    public void use(AssistantModel model, String key) {
        change(model, () -> vault.write(NAMES.get(model), key), Optional.of(makers.get(model).apply(key)));
    }

    @Override
    public void forget(AssistantModel model) {
        change(model, () -> vault.delete(NAMES.get(model)), Optional.empty());
    }

    private void change(AssistantModel model, Runnable save, Optional<Company> next) {
        synchronized (known) {
            try {
                save.run();
            } catch (SdkException failed) {
                LOG.error("The key of {} could not be changed: {}", model, failed.getClass().getSimpleName());
                throw AssistantException.unavailable("No pudimos guardar el cambio. Intenta de nuevo en unos minutos.");
            }
            known.put(model, next);
        }
    }

    private Optional<Company> company(AssistantModel model) {
        synchronized (known) {
            final Optional<Company> before = known.get(model);
            if (before != null) {
                return before;
            }
            try {
                final Optional<Company> read = vault.read(NAMES.get(model)).map(makers.get(model));
                known.put(model, read);
                return read;
            } catch (SdkException failed) {
                LOG.error("The key of {} could not be read: {}", model, failed.getClass().getSimpleName());
                return Optional.empty();
            }
        }
    }
}

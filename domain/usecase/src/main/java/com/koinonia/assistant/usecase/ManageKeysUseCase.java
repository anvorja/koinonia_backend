package com.koinonia.assistant.usecase;

import com.koinonia.access.People;
import com.koinonia.access.Supervision;
import com.koinonia.assistant.model.AssistantException;
import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.gateways.KeyChangeRepository;
import com.koinonia.assistant.model.gateways.LanguageModel;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.util.UUID;
import java.util.regex.Pattern;

/** The keys of the companies that answer. They are written once and never shown again. */
public class ManageKeysUseCase {
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9_-]{20,200}");
    private static final int ENDING = 4;

    private final Supervision supervision;
    private final People people;
    private final LanguageModel models;
    private final KeyChangeRepository changes;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ManageKeysUseCase(Supervision supervision, People people, LanguageModel models,
                             KeyChangeRepository changes, UnitOfWork unitOfWork, Clock clock) {
        this.supervision = supervision;
        this.people = people;
        this.models = models;
        this.changes = changes;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public void put(String subject, AssistantModel model, String written) {
        final UUID by = allowed(subject, model);
        final String key = written == null ? "" : written.strip();
        if (!KEY.matcher(key).matches()) {
            throw AssistantException.invalid("Eso no parece una clave. Cópiala completa, sin espacios.");
        }
        final LanguageModel.Check check = models.check(model, key);
        if (check == LanguageModel.Check.REFUSED) {
            throw AssistantException.invalid(model.company()
                    + " no reconoce esa clave. Revisa que esté completa y activa.");
        }
        if (check != LanguageModel.Check.KNOWN) {
            throw AssistantException.unavailable(model.company()
                    + " no respondió, así que no guardamos la clave. Intenta de nuevo en unos minutos.");
        }
        record(model, key.substring(key.length() - ENDING), by, () -> models.use(model, key));
    }

    public void remove(String subject, AssistantModel model) {
        final UUID by = allowed(subject, model);
        if (!models.isReady(model)) {
            throw AssistantException.notReady("No hay ninguna clave de " + model.company() + ".");
        }
        record(model, null, by, () -> models.forget(model));
    }

    private UUID allowed(String subject, AssistantModel model) {
        supervision.check(subject);
        if (model == null) {
            throw AssistantException.invalid("Elige una empresa.");
        }
        return people.caller(subject).id();
    }

    /** The key goes last: if it cannot be kept, nothing says that it was. */
    private void record(AssistantModel model, String ending, UUID by, Runnable change) {
        unitOfWork.run(() -> {
            changes.add(model, ending, by, clock.instant());
            change.run();
            return null;
        });
    }
}

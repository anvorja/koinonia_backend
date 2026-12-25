package com.koinonia.access.persistence;

import com.koinonia.access.model.AttemptLimit;
import com.koinonia.access.model.LimitedAction;
import com.koinonia.access.model.gateways.AttemptLimits;
import java.util.Map;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** The server does not start if the limit of an action is missing or is not valid. */
@Component
class ConfiguredAttemptLimits implements AttemptLimits {
    private final Map<LimitedAction, AttemptLimit> limits;

    ConfiguredAttemptLimits(Environment environment) {
        this.limits = Map.copyOf(Binder.get(environment)
                .bind("koinonia.access.limits", Bindable.mapOf(LimitedAction.class, AttemptLimit.class)).get());
        for (final LimitedAction action : LimitedAction.values()) {
            if (!limits.containsKey(action)) {
                throw new IllegalStateException("Missing limit for " + action);
            }
        }
    }

    @Override
    public AttemptLimit of(LimitedAction action) {
        return limits.get(action);
    }
}

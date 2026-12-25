package com.koinonia.access.model.gateways;

import com.koinonia.access.model.AttemptLimit;
import com.koinonia.access.model.LimitedAction;

/** Limits chosen in the configuration of the server. */
public interface AttemptLimits {
    AttemptLimit of(LimitedAction action);
}

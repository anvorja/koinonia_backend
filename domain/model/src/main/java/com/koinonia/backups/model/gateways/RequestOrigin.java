package com.koinonia.backups.model.gateways;

import com.koinonia.backups.model.Origin;

/** From where the current request comes. */
public interface RequestOrigin {
    Origin current();
}

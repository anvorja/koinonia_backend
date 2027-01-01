package com.koinonia.backups.model;

/** What a challenge is for. One made to add a device does not permit a copy. */
public enum Purpose {
    ADD_DEVICE,
    PERMIT,
    /** In the app, for what a computer asked. */
    APPROVE
}

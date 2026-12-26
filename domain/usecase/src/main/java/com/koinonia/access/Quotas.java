package com.koinonia.access;

/** Public API of the access module: stops who repeats an action too much. Call it outside a transaction. */
public interface Quotas {
    void searchTalents(String subject);

    void askForContact(String subject);
}

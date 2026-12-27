package com.koinonia.access;

/** Public API of the access module: stops who repeats an action too much. Call it outside a transaction. */
public interface Quotas {
    void searchTalents(String subject);

    void askForContact(String subject);

    /** Looks for someone by their code, to be family or to live together. */
    void askFamily(String subject);

    void searchNearby(String subject);

    void moveHome(String subject);

    void exportRecords(String subject);

    void askPrayer(String subject);
}

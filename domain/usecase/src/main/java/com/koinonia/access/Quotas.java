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

    /** Proposes or changes a group, looks for who hosts it, or asks to join one. */
    void askGroup(String subject);

    void signUpForEvent(String subject);

    void offerService(String subject);

    void askForCompany(String subject);

    /** Offers a car or asks for a place in one. */
    void askForTrip(String subject);

    void askAssistant(String subject);

    /** Gives, asks for or lends something. */
    void share(String subject);
}

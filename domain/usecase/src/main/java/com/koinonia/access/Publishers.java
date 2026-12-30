package com.koinonia.access;

/** Public API of the access module: who may speak for the church. Each one fails for anyone else. */
public interface Publishers {
    /** Writes, publishes and cancels what is in the agenda. */
    Identity agendaEditor(String subject);

    /** Says when the office attends and what the church says about itself. */
    Identity churchEditor(String subject);

    /** Prepares the texts of the first steps, which nobody else sees until they are approved. */
    Identity welcomeWriter(String subject);

    /** Decides what the church teaches in public. */
    Identity welcomeApprover(String subject);
}

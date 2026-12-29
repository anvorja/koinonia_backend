package com.koinonia.learning.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class LearningException extends DomainException {
    private LearningException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static LearningException invalid(String message) {
        return new LearningException("INVALID_LEARNING", ErrorKind.INVALID, message);
    }

    /** Same answer for what does not exist and for what this person may not see. */
    public static LearningException notFound() {
        return new LearningException("NOT_FOUND", ErrorKind.NOT_FOUND, "No lo encontramos. Actualiza la página.");
    }

    public static LearningException changed() {
        return new LearningException("LEARNING_CHANGED", ErrorKind.CONFLICT,
                "Esto cambió mientras lo mirabas. Actualiza la página.");
    }

    public static LearningException onlyCommunity() {
        return new LearningException("COMMUNITY_ONLY", ErrorKind.FORBIDDEN,
                "Esto se abre cuando la iglesia verifica tu cuenta.");
    }

    public static LearningException notReady(String message) {
        return new LearningException("NOT_READY", ErrorKind.CONFLICT, message);
    }

    public static LearningException ownProposal() {
        return new LearningException("OWN_PROPOSAL", ErrorKind.FORBIDDEN,
                "Es tuyo: debe revisarlo otra persona de la oficina.");
    }

    public static LearningException notForMinors() {
        return new LearningException("NOT_FOR_MINORS", ErrorKind.CONFLICT,
                "Para estar con menores hace falta la autorización de un pastor en «Tareas delicadas», "
                        + "con «Con niños o adolescentes».");
    }

    public static LearningException already(String message) {
        return new LearningException("ALREADY_THERE", ErrorKind.CONFLICT, message);
    }

    public static LearningException full(String message) {
        return new LearningException("FULL", ErrorKind.CONFLICT, message);
    }
}

package com.koinonia.emergency.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class EmergencyException extends DomainException {
    private EmergencyException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static EmergencyException invalid(String message) {
        return new EmergencyException("INVALID_EMERGENCY", ErrorKind.INVALID, message);
    }

    /** Same answer for what does not exist and for what this person may not see. */
    public static EmergencyException notFound() {
        return new EmergencyException("NOT_FOUND", ErrorKind.NOT_FOUND, "No lo encontramos. Actualiza la página.");
    }

    public static EmergencyException changed() {
        return new EmergencyException("EMERGENCY_CHANGED", ErrorKind.CONFLICT,
                "Esto cambió mientras lo mirabas. Actualiza la página.");
    }

    public static EmergencyException onlyResponsible() {
        return new EmergencyException("NOT_RESPONSIBLE", ErrorKind.FORBIDDEN,
                "Esto es solo para los pastores y las personas que ellos autorizan.");
    }

    public static EmergencyException onlyCommunity() {
        return new EmergencyException("COMMUNITY_ONLY", ErrorKind.FORBIDDEN,
                "Esto se abre cuando la iglesia verifica tu cuenta.");
    }

    public static EmergencyException notReady(String message) {
        return new EmergencyException("NOT_READY", ErrorKind.CONFLICT, message);
    }

    /** It never says which one nor why: a block between two people is private. */
    public static EmergencyException cannotGo() {
        return new EmergencyException("CANNOT_GO", ErrorKind.CONFLICT,
                "Una de esas personas no puede ir a este lugar. Elige a otra.");
    }

    public static EmergencyException alreadySent() {
        return new EmergencyException("ALREADY_SENT", ErrorKind.CONFLICT,
                "Ya hay personas asignadas para esta ayuda.");
    }

    public static EmergencyException tooMany() {
        return new EmergencyException("TOO_MANY_EMERGENCIES", ErrorKind.CONFLICT,
                "Ya hay " + Emergency.MAX_OPEN + " emergencias activas. Cierra una primero.");
    }
}

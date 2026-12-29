package com.koinonia.privacy.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class PrivacyException extends DomainException {

    private PrivacyException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static PrivacyException policyNotFound() {
        return new PrivacyException("POLICY_NOT_FOUND", ErrorKind.NOT_FOUND,
                "La iglesia todavía no ha publicado su política de datos.");
    }

    public static PrivacyException noPolicy() {
        return new PrivacyException("POLICY_NOT_PUBLISHED", ErrorKind.CONFLICT,
                "Todavía no puedes autorizarlo: la iglesia no ha publicado su política de datos.");
    }

    public static PrivacyException policyChanged() {
        return new PrivacyException("POLICY_CHANGED", ErrorKind.CONFLICT,
                "La política de datos cambió. Actualiza la página y léela antes de decidir.");
    }

    public static PrivacyException notExplained() {
        return new PrivacyException("POLICY_DOES_NOT_EXPLAIN", ErrorKind.CONFLICT,
                "Todavía no puedes autorizarlo: la política de datos aún no lo explica.");
    }

    public static PrivacyException needsParent() {
        return new PrivacyException("CONSENT_NEEDS_ANOTHER", ErrorKind.CONFLICT,
                "Antes debes autorizar la opción de la que depende esta.");
    }
}

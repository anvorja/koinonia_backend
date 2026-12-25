package com.koinonia.access.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class InvitationException extends DomainException {

    private InvitationException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    /** One answer for unknown, used, cancelled and expired codes, so trying codes teaches nothing. */
    public static InvitationException notValid() {
        return new InvitationException("INVITATION_NOT_VALID", ErrorKind.INVALID,
                "Esta invitación no es válida o ya venció. Revisa el código o pide una nueva.");
    }

    public static InvitationException alreadyVerified() {
        return new InvitationException("ALREADY_VERIFIED", ErrorKind.CONFLICT,
                "Tu cuenta ya está verificada. No necesitas esta invitación.");
    }

    public static InvitationException needsReview() {
        return new InvitationException("VERIFICATION_NEEDS_REVIEW", ErrorKind.CONFLICT,
                "La iglesia debe revisar tu cuenta antes de usar una invitación. Habla con ella.");
    }

    public static InvitationException invalidInvitee() {
        return new InvitationException("INVALID_INVITEE", ErrorKind.INVALID, "Escribe para quién es la invitación.");
    }

    public static InvitationException notPending() {
        return new InvitationException("INVITATION_NOT_PENDING", ErrorKind.CONFLICT,
                "Esta invitación ya no está pendiente. Actualiza la página.");
    }
}

package com.koinonia.family.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class FamilyException extends DomainException {

    private FamilyException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static FamilyException invalid(String message) {
        return new FamilyException("INVALID_FAMILY", ErrorKind.INVALID, message);
    }

    public static FamilyException notFound() {
        return new FamilyException("NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos eso. Actualiza la página.");
    }

    /** Same answer for a code that does not exist and for someone who cannot be asked. */
    public static FamilyException personNotFound() {
        return new FamilyException("PERSON_NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos a nadie con ese código. "
                + "Pídele que lo revise en su perfil, que su cuenta esté verificada y que active «Guardar mis datos».");
    }

    public static FamilyException notReady(String message) {
        return new FamilyException("NOT_READY", ErrorKind.CONFLICT, message);
    }

    public static FamilyException changed() {
        return new FamilyException("FAMILY_CHANGED", ErrorKind.CONFLICT,
                "Esto cambió mientras lo mirabas. Actualiza la página.");
    }

    public static FamilyException alreadyThere(String message) {
        return new FamilyException("ALREADY_THERE", ErrorKind.CONFLICT, message);
    }

    public static FamilyException tooMany(int max) {
        return new FamilyException("TOO_MANY", ErrorKind.CONFLICT, "Puedes tener hasta " + max + ".");
    }

    public static FamilyException policyChanged() {
        return new FamilyException("POLICY_CHANGED", ErrorKind.CONFLICT,
                "La política de datos cambió. Léela antes de autorizar.");
    }

    public static FamilyException ownCase() {
        return new FamilyException("OWN_CASE", ErrorKind.FORBIDDEN, "Lo tuyo lo debe revisar otra persona.");
    }
}

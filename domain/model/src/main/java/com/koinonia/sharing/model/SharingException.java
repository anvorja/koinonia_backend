package com.koinonia.sharing.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class SharingException extends DomainException {

    private SharingException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static SharingException invalid(String message) {
        return new SharingException("INVALID_SHARING", ErrorKind.INVALID, message);
    }

    public static SharingException notFound() {
        return new SharingException("NOT_FOUND", ErrorKind.NOT_FOUND, "No lo encontramos. Actualiza la página.");
    }

    public static SharingException changed() {
        return new SharingException("SHARING_CHANGED", ErrorKind.CONFLICT,
                "Esto cambió mientras lo mirabas. Actualiza la página.");
    }

    public static SharingException onlyCommunity() {
        return new SharingException("ONLY_COMMUNITY", ErrorKind.FORBIDDEN,
                "Las donaciones y los préstamos son para personas verificadas por la iglesia.");
    }

    public static SharingException notReady(String message) {
        return new SharingException("NOT_READY", ErrorKind.CONFLICT, message);
    }

    public static SharingException tooMany(int max) {
        return new SharingException("TOO_MANY", ErrorKind.CONFLICT,
                "Puedes tener hasta " + max + " a la vez. Termina o retira alguno antes de agregar otro.");
    }

    public static SharingException someoneElse() {
        return new SharingException("SOMEONE_ELSE", ErrorKind.CONFLICT,
                "Esto es tuyo. Debe atenderlo otra persona de la oficina.");
    }

    public static SharingException daysTaken() {
        return new SharingException("DAYS_TAKEN", ErrorKind.CONFLICT, "Esos días ya están ocupados. Elige otros.");
    }

    public static SharingException stillOut() {
        return new SharingException("STILL_OUT", ErrorKind.CONFLICT,
                "Ya se entregó. Primero debe volver a su dueño.");
    }

    public static SharingException notFit() {
        return invalid("Solo recibimos medicinas cerradas, en su empaque, que no sean de control especial ni "
                + "necesiten nevera. Confírmalo para continuar.");
    }

    public static SharingException notEnough(String left) {
        return new SharingException("NOT_ENOUGH", ErrorKind.CONFLICT, "No alcanza. Solo hay " + left + ".");
    }

    public static SharingException notAllowed() {
        return new SharingException("NOT_ALLOWED", ErrorKind.FORBIDDEN,
                "Esto es para la oficina y para quienes un pastor autorizó.");
    }

    public static SharingException onlyHealth() {
        return new SharingException("ONLY_HEALTH", ErrorKind.FORBIDDEN,
                "Las medicinas las entrega la persona del área de la salud.");
    }

    public static SharingException notChecked() {
        return new SharingException("NOT_CHECKED", ErrorKind.CONFLICT,
                "Falta que la persona del área de la salud revise esta medicina.");
    }

    public static SharingException expired() {
        return new SharingException("EXPIRED", ErrorKind.CONFLICT, "Ya venció. No se puede entregar.");
    }

    public static SharingException prescriptionNeeded() {
        return new SharingException("PRESCRIPTION_NEEDED", ErrorKind.INVALID,
                "Se necesita fórmula médica vigente. Pídela y marca que la viste.");
    }
}

package com.koinonia.backups.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class BackupException extends DomainException {
    private static final String NOT_PROVED = "DEVICE_NOT_PROVED";
    private static final String WRONG_NUMBER = "WRONG_NUMBER";

    private BackupException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    /** Someone answered wrong, which is not the same as something being missing. */
    public boolean isAttempt() {
        return NOT_PROVED.equals(getCode()) || WRONG_NUMBER.equals(getCode());
    }

    public static BackupException codeNeeded() {
        return new BackupException("CODE_NEEDED", ErrorKind.CONFLICT,
                "Escribe otra vez el código de tu app de autenticación. Sirve durante 10 minutos.");
    }

    public static BackupException notProved() {
        return new BackupException(NOT_PROVED, ErrorKind.INVALID,
                "No pudimos comprobar tu equipo. Inténtalo de nuevo.");
    }

    public static BackupException invalidDevice() {
        return new BackupException("INVALID_DEVICE", ErrorKind.INVALID,
                "Escribe un nombre de hasta 40 letras y marca que firmaste el compromiso.");
    }

    public static BackupException tooManyDevices() {
        return new BackupException("TOO_MANY_DEVICES", ErrorKind.CONFLICT,
                "Ya hay 5 equipos. Quita uno que no uses.");
    }

    public static BackupException notFound() {
        return new BackupException("NOT_FOUND", ErrorKind.NOT_FOUND, "Ese equipo ya no está.");
    }

    public static BackupException notPermitted() {
        return new BackupException("COPY_NOT_PERMITTED", ErrorKind.CONFLICT,
                "El permiso terminó. Activa otra vez «Permitir la copia».");
    }

    public static BackupException onlyWeb() {
        return new BackupException("ONLY_IN_THE_WEB", ErrorKind.CONFLICT,
                "La copia se pide desde la web, en un computador.");
    }

    public static BackupException deviceWaiting() {
        return new BackupException("DEVICE_WAITING", ErrorKind.CONFLICT,
                "Ese equipo es nuevo: por seguridad empieza a servir 24 horas después de agregarlo.");
    }

    public static BackupException wrongNumber() {
        return new BackupException(WRONG_NUMBER, ErrorKind.INVALID,
                "Ese no es el número que muestra el computador. Después de tres errores hay que pedirla de nuevo.");
    }

    public static BackupException requestEnded() {
        return new BackupException("REQUEST_ENDED", ErrorKind.CONFLICT,
                "Ese pedido ya terminó. Pide la copia otra vez en el computador.");
    }

    public static BackupException locked() {
        return new BackupException("BACKUP_LOCKED", ErrorKind.TOO_MANY,
                "Hubo varios intentos que no se pudieron comprobar. Por seguridad, espera una hora.");
    }

    public static BackupException tooSoon() {
        return new BackupException("COPY_TOO_SOON", ErrorKind.TOO_MANY,
                "Ya se descargó una copia en las últimas 24 horas.");
    }

    public static BackupException unavailable() {
        return new BackupException("COPY_UNAVAILABLE", ErrorKind.UNAVAILABLE,
                "No pudimos hacer la copia. No se descargó nada. Inténtalo en unos minutos.");
    }
}

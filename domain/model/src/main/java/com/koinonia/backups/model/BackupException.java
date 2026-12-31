package com.koinonia.backups.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class BackupException extends DomainException {
    private BackupException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static BackupException codeNeeded() {
        return new BackupException("CODE_NEEDED", ErrorKind.CONFLICT,
                "Escribe otra vez el código de tu app de autenticación. Sirve durante 10 minutos.");
    }

    public static BackupException notProved() {
        return new BackupException("DEVICE_NOT_PROVED", ErrorKind.INVALID,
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

    public static BackupException tooSoon() {
        return new BackupException("COPY_TOO_SOON", ErrorKind.TOO_MANY,
                "Ya se descargó una copia en las últimas 24 horas.");
    }

    public static BackupException unavailable() {
        return new BackupException("COPY_UNAVAILABLE", ErrorKind.UNAVAILABLE,
                "No pudimos hacer la copia. No se descargó nada. Inténtalo en unos minutos.");
    }
}

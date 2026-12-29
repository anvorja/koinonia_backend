package com.koinonia.trips.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class TripException extends DomainException {
    private TripException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static TripException invalid(String message) {
        return new TripException("INVALID_TRIP", ErrorKind.INVALID, message);
    }

    /** Same answer for what does not exist and for what this person may not see. */
    public static TripException notFound() {
        return new TripException("NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos ese viaje.");
    }

    public static TripException changed() {
        return new TripException("TRIP_CHANGED", ErrorKind.CONFLICT,
                "Este viaje cambió mientras lo mirabas. Actualiza la página.");
    }

    public static TripException onlyCommunity() {
        return new TripException("COMMUNITY_ONLY", ErrorKind.FORBIDDEN,
                "Esto se abre cuando la iglesia verifica tu cuenta.");
    }

    public static TripException notReady(String message) {
        return new TripException("NOT_READY", ErrorKind.CONFLICT, message);
    }

    public static TripException notDriver() {
        return new TripException("NOT_DRIVER", ErrorKind.FORBIDDEN,
                "Para llevar personas, un pastor debe autorizarte ese día. Habla con él y dale tu código.");
    }

    public static TripException eventNotFound() {
        return new TripException("EVENT_NOT_FOUND", ErrorKind.NOT_FOUND,
                "Ese encuentro ya no está en la agenda. Elige otro.");
    }

    public static TripException full() {
        return new TripException("TRIP_FULL", ErrorKind.CONFLICT, "Este viaje no tiene tantos cupos libres.");
    }

    public static TripException over() {
        return new TripException("TRIP_OVER", ErrorKind.CONFLICT, "Este viaje ya no recibe personas.");
    }

    public static TripException alreadyAsked() {
        return new TripException("ALREADY_ASKED", ErrorKind.CONFLICT,
                "Ya pediste cupo en este viaje. Mira si hay otro.");
    }

    public static TripException tooMany() {
        return new TripException("TOO_MANY_TRIPS", ErrorKind.CONFLICT,
                "Ya tienes " + Trip.MAX_OPEN + " viajes abiertos. Termina alguno primero.");
    }
}

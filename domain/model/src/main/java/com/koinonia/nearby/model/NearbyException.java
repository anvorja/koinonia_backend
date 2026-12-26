package com.koinonia.nearby.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class NearbyException extends DomainException {

    private NearbyException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static NearbyException invalid(String message) {
        return new NearbyException("INVALID_PLACE", ErrorKind.INVALID, message);
    }

    public static NearbyException notReady(String message) {
        return new NearbyException("NOT_READY", ErrorKind.CONFLICT, message);
    }
}

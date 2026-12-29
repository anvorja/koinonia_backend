package com.koinonia.market.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class MarketException extends DomainException {
    private MarketException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static MarketException invalid(String message) {
        return new MarketException("INVALID_MARKET", ErrorKind.INVALID, message);
    }

    /** Same answer for what does not exist and for what this person may not see. */
    public static MarketException notFound() {
        return new MarketException("NOT_FOUND", ErrorKind.NOT_FOUND, "No lo encontramos. Actualiza la página.");
    }

    public static MarketException changed() {
        return new MarketException("MARKET_CHANGED", ErrorKind.CONFLICT,
                "Esto cambió mientras lo mirabas. Actualiza la página.");
    }

    public static MarketException onlyCommunity() {
        return new MarketException("COMMUNITY_ONLY", ErrorKind.FORBIDDEN,
                "Esto se abre cuando la iglesia verifica tu cuenta.");
    }

    public static MarketException notReady(String message) {
        return new MarketException("NOT_READY", ErrorKind.CONFLICT, message);
    }

    public static MarketException ownAd() {
        return new MarketException("OWN_AD", ErrorKind.FORBIDDEN,
                "Es tuyo: debe revisarlo otra persona de la oficina.");
    }

    public static MarketException already(String message) {
        return new MarketException("ALREADY_THERE", ErrorKind.CONFLICT, message);
    }

    public static MarketException full(String message) {
        return new MarketException("FULL", ErrorKind.CONFLICT, message);
    }
}

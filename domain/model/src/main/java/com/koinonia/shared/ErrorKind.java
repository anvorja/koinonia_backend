package com.koinonia.shared;

/** Nature of a business error. Each entry point translates it to its own protocol. */
public enum ErrorKind {
    INVALID,
    NOT_FOUND,
    CONFLICT,
    FORBIDDEN,
    TOO_MANY,
    /** Something we depend on does not answer. */
    UNAVAILABLE
}

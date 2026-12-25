package com.koinonia.shared;

/** Expected business error with a stable code and a message that is safe to show. */
public abstract class DomainException extends RuntimeException {
    private final String code;
    private final ErrorKind kind;

    protected DomainException(String code, ErrorKind kind, String message) {
        super(message);
        this.code = code;
        this.kind = kind;
    }

    public String getCode() {
        return code;
    }

    public ErrorKind getKind() {
        return kind;
    }
}

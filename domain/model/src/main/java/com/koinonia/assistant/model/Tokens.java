package com.koinonia.assistant.model;

/**
 * What a company says that a question used.
 *
 * @param fresh   read for the first time
 * @param cached  read again, much cheaper
 * @param stored  read for the first time and kept for the next question
 * @param written what the model answered
 */
public record Tokens(long fresh, long cached, long stored, long written) {
    public static final Tokens NONE = new Tokens(0, 0, 0, 0);

    public long read() {
        return fresh + cached + stored;
    }
}

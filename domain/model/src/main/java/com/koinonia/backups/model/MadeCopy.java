package com.koinonia.backups.model;

import java.io.IOException;
import java.io.OutputStream;

/** A copy already complete and encrypted, waiting to be delivered. Closing it erases it from the server. */
public interface MadeCopy extends AutoCloseable {
    long size();

    String digest();

    void writeTo(OutputStream out) throws IOException;

    @Override
    void close();
}

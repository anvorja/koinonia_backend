package com.koinonia.shared;

import java.util.function.Supplier;

/** Runs several changes as one: all of them are stored or none is. */
public interface UnitOfWork {
    <T> T run(Supplier<T> work);
}

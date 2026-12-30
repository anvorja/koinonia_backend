package com.koinonia.assistant.language;

import java.util.Map;
import java.util.Optional;

/** Where the keys are kept. */
interface Vault {
    Optional<String> read(String name);

    void write(String name, String key);

    void delete(String name);

    /** For a computer of development: what is changed here is lost when the server stops. */
    record InMemory(Map<String, String> keys) implements Vault {
        @Override
        public Optional<String> read(String name) {
            return Optional.ofNullable(keys.get(name)).map(String::strip).filter(key -> !key.isEmpty());
        }

        @Override
        public void write(String name, String key) {
            keys.put(name, key);
        }

        @Override
        public void delete(String name) {
            keys.remove(name);
        }
    }
}

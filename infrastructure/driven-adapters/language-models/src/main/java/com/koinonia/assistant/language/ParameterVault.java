package com.koinonia.assistant.language;

import java.util.Optional;
import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.ParameterNotFoundException;
import software.amazon.awssdk.services.ssm.model.ParameterType;

/** Encrypted in AWS. The server may read, write and delete only these keys. */
record ParameterVault(SsmClient client, String path) implements Vault {
    @Override
    public Optional<String> read(String name) {
        try {
            return Optional.of(client.getParameter(request -> request.name(path + "/" + name).withDecryption(true))
                    .parameter().value());
        } catch (ParameterNotFoundException none) {
            return Optional.empty();
        }
    }

    @Override
    public void write(String name, String key) {
        client.putParameter(request -> request.name(path + "/" + name).value(key).type(ParameterType.SECURE_STRING)
                .overwrite(true));
    }

    @Override
    public void delete(String name) {
        try {
            client.deleteParameter(request -> request.name(path + "/" + name));
        } catch (ParameterNotFoundException already) {
            // Someone removed it before.
        }
    }
}

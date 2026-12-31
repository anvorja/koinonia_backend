package com.koinonia.backups.files;

import com.koinonia.backups.model.gateways.CopyMaker;
import com.koinonia.backups.model.gateways.DeviceProofs;
import java.io.IOException;
import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableConfigurationProperties(BackupProperties.class)
class BackupConfig {
    @Bean
    DeviceProofs deviceProofs(@Value("${koinonia.identity.web-base-url}") String page, JsonMapper json) {
        return new WebDeviceProofs(URI.create(page), json);
    }

    /** With the owner of the tables, which the application already has to change them at startup. */
    @Bean
    CopyMaker copyMaker(BackupProperties settings, @Value("${spring.datasource.url}") String address,
                        @Value("${spring.flyway.user}") String user,
                        @Value("${spring.flyway.password}") String password) throws IOException {
        return new PostgresCopyMaker(settings, URI.create(address.substring("jdbc:".length())), user, password,
                EncryptedFile.certificate(settings.certificate().getInputStream()));
    }
}

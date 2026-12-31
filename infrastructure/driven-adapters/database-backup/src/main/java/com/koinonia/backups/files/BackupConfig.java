package com.koinonia.backups.files;

import com.koinonia.backups.model.gateways.AuditTrail;
import com.koinonia.backups.model.gateways.CopyMaker;
import com.koinonia.backups.model.gateways.DeviceProofs;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableConfigurationProperties(BackupProperties.class)
class BackupConfig {
    private static final Logger LOG = LoggerFactory.getLogger(BackupConfig.class);
    private static final Duration PATIENCE = Duration.ofSeconds(3);

    @Bean
    DeviceProofs deviceProofs(@Value("${koinonia.identity.web-base-url}") String page, JsonMapper json) {
        return new WebDeviceProofs(URI.create(page), json);
    }

    /** The permission comes from the role of the server. */
    @Bean
    AuditTrail auditTrail(BackupProperties settings, JsonMapper json) {
        if (settings.auditGroup() == null || settings.auditGroup().isBlank()) {
            return event -> LOG.info("Backups: {} by account {}", event.kind(), event.madeBy());
        }
        return new CloudWatchTrail(UrlConnectionHttpClient.builder().connectionTimeout(PATIENCE)
                .socketTimeout(PATIENCE).build(), DefaultCredentialsProvider.builder().build(), json,
                URI.create("https://logs." + settings.auditRegion() + ".amazonaws.com/"), settings.auditRegion(),
                settings.auditGroup());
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

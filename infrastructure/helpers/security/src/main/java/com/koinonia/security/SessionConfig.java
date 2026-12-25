package com.koinonia.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.GenericConversionService;
import org.springframework.core.serializer.support.DeserializingConverter;
import org.springframework.core.serializer.support.SerializationFailedException;
import org.springframework.core.serializer.support.SerializingConverter;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;

/** The sessions of the web app live in the database, so they survive a new version of the server. */
@Configuration
class SessionConfig {
    private static final Logger LOG = LoggerFactory.getLogger(SessionConfig.class);

    /** The default keeps the tokens in memory, apart from the session, and would lose them. */
    @Bean
    OAuth2AuthorizedClientRepository authorizedClients() {
        return new HttpSessionOAuth2AuthorizedClientRepository();
    }

    /**
     * A new version of a library may not understand what the previous one saved. That person signs in again instead of
     * getting an error on every page. The name is the one that Spring Session looks for.
     */
    @Bean(name = "springSessionConversionService", defaultCandidate = false)
    ConversionService sessionConversion() {
        final DeserializingConverter reader = new DeserializingConverter(SessionConfig.class.getClassLoader());
        final GenericConversionService conversion = new GenericConversionService();
        conversion.addConverter(Object.class, byte[].class, new SerializingConverter());
        conversion.addConverter(byte[].class, Object.class, bytes -> {
            try {
                return reader.convert(bytes);
            } catch (SerializationFailedException e) {
                LOG.warn("A saved session could not be read: {}", String.valueOf(e.getMostSpecificCause()));
                return null;
            }
        });
        return conversion;
    }
}

package com.koinonia.assistant.persistence;

import com.koinonia.assistant.model.Protection;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/** The server does not start if a limit of the assistant is missing or is not valid. */
@Configuration
class ProtectionConfig {
    @Bean
    Protection protection(Environment environment) {
        return Binder.get(environment).bind("koinonia.assistant.protection", Protection.class).get();
    }
}

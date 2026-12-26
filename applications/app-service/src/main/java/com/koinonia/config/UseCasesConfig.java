package com.koinonia.config;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.random.RandomGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;

/** Registers every use case of every module; use cases stay free of Spring annotations. */
@Configuration
@ComponentScan(basePackages = "com.koinonia",
        includeFilters = @ComponentScan.Filter(type = FilterType.REGEX,
                pattern = "^com\\.koinonia\\.[a-z]+\\.usecase\\..+UseCase$"),
        useDefaultFilters = false)
public class UseCasesConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** Nobody can guess what it gives next, not even with everything it gave before. */
    @Bean
    RandomGenerator random() {
        return new SecureRandom();
    }
}

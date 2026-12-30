package com.koinonia.planner.persistence;

import com.koinonia.planner.model.StreetMap;
import com.koinonia.planner.model.Streets;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class PlannerStreetsConfig {
    /** Read once from its file: it is the same for everyone. */
    @Bean
    Streets streets() {
        return new StreetMap();
    }
}

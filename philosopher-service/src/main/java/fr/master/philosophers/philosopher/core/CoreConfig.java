package fr.master.philosophers.philosopher.core;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CoreConfig {

    @Bean
    LogicalClock logicalClock() {
        return new LogicalClock();
    }
}

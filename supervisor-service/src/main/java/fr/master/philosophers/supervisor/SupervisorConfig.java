package fr.master.philosophers.supervisor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SupervisorConfig {

    @Bean
    ForkTable forkTable(@Value("${supervisor.forks:5}") int forks,
                        @Value("${supervisor.race-delay-ms:50}") long raceDelayMs) {
        return new ForkTable(forks, raceDelayMs);
    }
}

package fr.master.philosophers.monitor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MonitorConfig {

    @Bean
    MonitorService monitorService(@Value("${monitor.philosophers:5}") int philosophers,
                                  @Value("${monitor.deadlock-after-ms:15000}") long deadlockAfterMs) {
        return new MonitorService(philosophers, deadlockAfterMs);
    }
}

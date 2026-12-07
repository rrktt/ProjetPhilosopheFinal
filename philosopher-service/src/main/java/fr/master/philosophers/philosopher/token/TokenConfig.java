package fr.master.philosophers.philosopher.token;

import fr.master.philosophers.philosopher.core.LogicalClock;
import fr.master.philosophers.philosopher.core.PhilosopherProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "philosopher.mode", havingValue = "token")
public class TokenConfig {

    private static final Logger log = LoggerFactory.getLogger(TokenNode.class);

    @Bean(initMethod = "start", destroyMethod = "stop")
    TokenNode tokenNode(PhilosopherProperties props, LogicalClock clock) {
        return new TokenNode(props.id(), props.count(), props.forks(), clock,
                new HttpTokenNetwork(props.peers()), 1000, log::info);
    }
}

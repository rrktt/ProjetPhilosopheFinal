package fr.master.philosophers.philosopher.token;

import java.util.List;

import fr.master.philosophers.philosopher.core.ForkStrategy;
import fr.master.philosophers.philosopher.core.PhilosopherProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "philosopher.mode", havingValue = "token")
public class TokenForkStrategy implements ForkStrategy {

    private final TokenNode node;
    private final PhilosopherProperties props;

    public TokenForkStrategy(TokenNode node, PhilosopherProperties props) {
        this.node = node;
        this.props = props;
    }

    @Override
    public void acquire() throws InterruptedException {
        node.acquire();
    }

    @Override
    public void release() {
        node.release();
    }

    @Override
    public List<Integer> forks() {
        return props.forks();
    }
}

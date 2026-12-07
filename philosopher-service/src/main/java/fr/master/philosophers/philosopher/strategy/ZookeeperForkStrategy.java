package fr.master.philosophers.philosopher.strategy;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import fr.master.philosophers.philosopher.core.ForkStrategy;
import fr.master.philosophers.philosopher.core.PhilosopherProperties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.apache.curator.framework.CuratorFramework;
import org.apache.curator.framework.CuratorFrameworkFactory;
import org.apache.curator.framework.recipes.locks.InterProcessMultiLock;
import org.apache.curator.retry.ExponentialBackoffRetry;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Partie 3.4 : verrou distribué ZooKeeper (Apache Curator).
 * Une fourchette = un verrou /philosophers/forks/&lt;i&gt;. InterProcessMultiLock prend les deux verrous
 * dans l'ordre de la liste : on les trie par numéro croissant (hiérarchie des ressources), ce qui
 * interdit l'attente circulaire et donc l'interblocage.
 */
@Component
@ConditionalOnProperty(name = "philosopher.mode", havingValue = "zookeeper")
public class ZookeeperForkStrategy implements ForkStrategy {

    private final PhilosopherProperties props;
    private CuratorFramework client;
    private InterProcessMultiLock lock;

    public ZookeeperForkStrategy(PhilosopherProperties props) {
        this.props = props;
    }

    @PostConstruct
    void connect() {
        client = CuratorFrameworkFactory.newClient(props.zookeeper(), new ExponentialBackoffRetry(500, 5));
        client.start();
        List<String> paths = new ArrayList<>();
        for (int fork : new TreeSet<>(props.forks())) {
            paths.add("/philosophers/forks/" + fork);
        }
        lock = new InterProcessMultiLock(client, paths);
    }

    @PreDestroy
    void close() {
        if (client != null) {
            client.close();
        }
    }

    @Override
    public void acquire() {
        try {
            lock.acquire();
        } catch (Exception e) {
            throw new IllegalStateException("Acquisition du verrou ZooKeeper impossible", e);
        }
    }

    @Override
    public void release() {
        try {
            lock.release();
        } catch (Exception e) {
            throw new IllegalStateException("Libération du verrou ZooKeeper impossible", e);
        }
    }

    @Override
    public List<Integer> forks() {
        return props.forks();
    }
}

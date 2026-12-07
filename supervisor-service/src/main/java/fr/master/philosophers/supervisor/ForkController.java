package fr.master.philosophers.supervisor;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API REST du superviseur. Il ne décide de rien : il attribue une fourchette si elle est libre et
 * accepte sa restitution (partie 2), ou attribue deux fourchettes d'un coup (partie 3).
 */
@RestController
public class ForkController {

    private final ForkTable table;

    public ForkController(ForkTable table) {
        this.table = table;
    }

    // ---- Partie 2 : une fourchette à la fois ----

    @GetMapping("/forks/{fork}/available")
    public boolean available(@PathVariable("fork") int fork) {
        return table.isAvailable(fork);
    }

    @PostMapping("/forks/{fork}/take")
    public boolean take(@PathVariable("fork") int fork, @RequestParam("philosopher") int philosopher) {
        return table.take(fork, philosopher);
    }

    @PostMapping("/forks/{fork}/release")
    public void release(@PathVariable("fork") int fork, @RequestParam("philosopher") int philosopher) {
        table.release(fork, philosopher);
    }

    // ---- Partie 3 : les deux fourchettes d'un coup ----

    @PostMapping("/forks/acquire-nolock")
    public boolean acquireNoLock(@RequestParam("philosopher") int philosopher,
                                 @RequestParam("first") int first, @RequestParam("second") int second) {
        return table.acquireBothNoLock(philosopher, first, second);
    }

    @PostMapping("/forks/acquire")
    public boolean acquire(@RequestParam("philosopher") int philosopher,
                           @RequestParam("first") int first, @RequestParam("second") int second) {
        return table.acquireBoth(philosopher, first, second);
    }

    @PostMapping("/forks/release-both")
    public void releaseBoth(@RequestParam("philosopher") int philosopher,
                            @RequestParam("first") int first, @RequestParam("second") int second) {
        table.releaseBoth(philosopher, first, second);
    }

    // ---- Observation ----

    @GetMapping("/forks")
    public Map<String, Object> state() {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("owners", table.owners());
        state.put("violations", table.violations());
        return state;
    }

    @PostMapping("/forks/reset")
    public void reset() {
        table.reset();
    }
}

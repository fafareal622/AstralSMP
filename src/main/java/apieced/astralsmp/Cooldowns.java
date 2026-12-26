package apieced.astralsmp;

import java.util.*;
import java.util.function.Predicate;

/** Shared by every star and ability. Counts down faster during flow state. */
public class Cooldowns {
    private final Map<UUID, Map<String, Double>> left = new HashMap<>();

    public void start(UUID id, String ability, int seconds) {
        left.computeIfAbsent(id, k -> new HashMap<>()).put(ability, seconds * 20.0);
    }

    public int secondsLeft(UUID id, String ability) {
        double ticks = left.getOrDefault(id, Map.of()).getOrDefault(ability, 0.0);
        return (int) Math.ceil(ticks / 20.0);
    }

    public void tick(Predicate<UUID> boosted) {
        left.forEach((id, map) -> {
            double step = boosted.test(id) ? 1.25 : 1.0;
            map.replaceAll((ability, ticks) -> ticks - step);
            map.values().removeIf(ticks -> ticks <= 0);
        });
    }
}

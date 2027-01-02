package apieced.astralsmp;

import java.util.*;
import java.util.function.Predicate;

/** Ability cooldowns. Each star has its own, so swapping stars doesn't reset or share them. */
public class Cooldowns {
    public record Ready(UUID player, StarType star, Ability ability) {}

    private record Key(StarType star, Ability ability) {}

    private final Map<UUID, Map<Key, Double>> left = new HashMap<>();

    public void start(UUID id, StarType star, Ability ability, int seconds) {
        left.computeIfAbsent(id, k -> new HashMap<>()).put(new Key(star, ability), seconds * 20.0);
    }

    public int secondsLeft(UUID id, StarType star, Ability ability) {
        return (int) Math.ceil(left.getOrDefault(id, Map.of()).getOrDefault(new Key(star, ability), 0.0) / 20);
    }

    /** Forgets all of a player's cooldowns. */
    public void clear(UUID id) {
        left.remove(id);
    }

    /** Shortens both of a star's cooldowns. */
    public void reduce(UUID id, StarType star, int seconds) {
        for (Ability ability : Ability.values()) reduce(id, star, ability, seconds * 20.0);
    }

    /** Ends a cooldown early. The player is told at the next tick, like any other. */
    public void finish(UUID id, StarType star, Ability ability) {
        reduce(id, star, ability, Double.MAX_VALUE);
    }

    private void reduce(UUID id, StarType star, Ability ability, double ticks) {
        Map<Key, Double> map = left.get(id);
        if (map != null) map.computeIfPresent(new Key(star, ability), (k, v) -> Math.max(0, v - ticks));
    }

    /** Counts down one tick, 25% faster for boosted players. Returns the abilities that became ready. */
    public List<Ready> tick(Predicate<UUID> boosted) {
        List<Ready> ready = new ArrayList<>();
        left.entrySet().removeIf(player -> {
            double step = boosted.test(player.getKey()) ? 1.25 : 1;
            player.getValue().entrySet().removeIf(entry -> {
                entry.setValue(entry.getValue() - step);
                if (entry.getValue() > 0) return false;
                ready.add(new Ready(player.getKey(), entry.getKey().star(), entry.getKey().ability()));
                return true;
            });
            return player.getValue().isEmpty();
        });
        return ready;
    }
}

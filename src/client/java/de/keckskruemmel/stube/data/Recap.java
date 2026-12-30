package de.keckskruemmel.stube.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Everything the statistics of all worlds say, added up. */
public final class Recap {
    public record Top(String id, long count) {}
    public enum Type { MINER, TRAVELLER, FIGHTER, BUILDER, SURVIVOR }

    public static volatile Recap current = new Recap();

    private final Map<String, Map<String, Long>> groups = new HashMap<>();
    public int worlds;

    public void add(JsonObject stats) {
        if (stats == null) return;
        worlds++;
        for (Map.Entry<String, JsonElement> g : stats.entrySet()) {
            if (!(g.getValue() instanceof JsonObject values)) continue;
            Map<String, Long> sum = groups.computeIfAbsent(g.getKey(), k -> new HashMap<>());
            for (Map.Entry<String, JsonElement> v : values.entrySet()) {
                try {
                    sum.merge(v.getKey(), v.getValue().getAsLong(), Long::sum);
                } catch (RuntimeException ignored) {
                    // not a number, some mod had other plans
                }
            }
        }
    }

    public long get(String group, String key) { return groups.getOrDefault("minecraft:" + group, Map.of()).getOrDefault("minecraft:" + key, 0L); }

    public long total(String group) { return groups.getOrDefault("minecraft:" + group, Map.of()).values().stream().mapToLong(Long::longValue).sum(); }

    public List<Top> top(String group, int n) {
        return groups.getOrDefault("minecraft:" + group, Map.of()).entrySet().stream().filter(e -> e.getValue() > 0)
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey())).limit(n).map(e -> new Top(e.getKey(), e.getValue())).toList();
    }

    /** Ways to travel, in centimetres. Falling does not count as travelling. */
    public List<Top> travel(int n) {
        return groups.getOrDefault("minecraft:custom", Map.of()).entrySet().stream()
            .filter(e -> e.getValue() > 0 && e.getKey().endsWith("_one_cm") && !e.getKey().equals("minecraft:fall_one_cm"))
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey())).limit(n).map(e -> new Top(e.getKey(), e.getValue())).toList();
    }

    public double kilometres() { return travel(100).stream().mapToLong(Top::count).sum() / 100_000.0; }

    public long seconds() { return Math.max(get("custom", "play_time"), get("custom", "play_one_minute")) / 20; }

    /** Blocks put down. Only items that are blocks count. */
    public long placed() {
        long n = 0;
        for (Map.Entry<String, Long> e : groups.getOrDefault("minecraft:used", Map.of()).entrySet()) {
            var id = net.minecraft.resources.Identifier.tryParse(e.getKey());
            if (id != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(id) instanceof net.minecraft.world.item.BlockItem) n += e.getValue();
        }
        return n;
    }

    public boolean empty() { return seconds() < 60; }

    /** What stands out most compared to an average hour of survival. */
    public Type type() {
        double h = Math.max(1, seconds() / 3600.0);
        double[] score = {total("mined") / h / 420, kilometres() / h / 9, get("custom", "mob_kills") / h / 28, placed() / h / 230, 0.6};
        int best = 4;
        for (int i = 0; i < score.length; i++) if (score[i] > score[best]) best = i;
        return Type.values()[best];
    }
}

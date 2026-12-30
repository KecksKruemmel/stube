package de.keckskruemmel.stube.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.keckskruemmel.stube.StubeClient;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/** Collects achievements: live while playing, and from every existing save, so old worlds count too. */
public final class TrophyTracker {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT);

    public record Totals(long seconds, long diamonds, long dragons, long deaths) {
        public static final Totals NONE = new Totals(0, 0, 0, 0);
        public int hours() { return (int) (seconds / 3600); }
    }

    public static volatile Totals totals = Totals.NONE;

    private TrophyTracker() {}

    public static void onAdvancements(Map<Identifier, AdvancementProgress> progress) {
        Store store = Store.get();
        boolean changed = false;
        for (Map.Entry<Identifier, AdvancementProgress> e : progress.entrySet()) {
            if (!e.getKey().getNamespace().equals("minecraft") || !e.getValue().isDone()) continue;
            Trophy t = Trophy.byAdvancement(e.getKey().getPath());
            if (t == null) continue;
            var date = e.getValue().getFirstProgressDate();
            changed |= store.unlock(t, date == null ? System.currentTimeMillis() : date.toEpochMilli(), currentPlace());
        }
        if (changed) Util.ioPool().execute(store::save);
    }

    public static String currentPlace() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSingleplayerServer() != null) return mc.getSingleplayerServer().getWorldData().getLevelName();
        return mc.getCurrentServer() != null ? mc.getCurrentServer().name : "";
    }

    /** Reads advancements and statistics of all saves in the background. */
    public static CompletableFuture<Void> scanSaves(Path saves, UUID player, Map<String, String> worldNames) {
        return CompletableFuture.runAsync(() -> {
            Store store = Store.get();
            boolean changed = false;
            long ticks = 0, diamonds = 0, dragons = 0, deaths = 0;
            List<Path> worlds = List.of();
            try (Stream<Path> s = Files.list(saves)) {
                worlds = s.filter(Files::isDirectory).toList();
            } catch (Exception ignored) {
                // no saves folder yet
            }
            for (Path world : worlds) {
                String folder = world.getFileName().toString();
                String name = worldNames.getOrDefault(folder, folder);
                try {
                    changed |= readAdvancements(world.resolve("advancements").resolve(player + ".json"), name, store);
                    JsonObject stats = readStats(world.resolve("stats").resolve(player + ".json"));
                    ticks += stat(stats, "custom", "play_time");
                    deaths += stat(stats, "custom", "deaths");
                    dragons += stat(stats, "killed", "ender_dragon");
                    diamonds += stat(stats, "mined", "diamond_ore") + stat(stats, "mined", "deepslate_diamond_ore");
                } catch (Exception e) {
                    StubeClient.LOG.warn("Skipping unreadable save data in {}", folder, e);
                }
            }
            Totals t = new Totals(ticks / 20 + store.multiplayerSeconds, diamonds, dragons, deaths);
            totals = t;
            for (Trophy trophy : Trophy.values()) {
                if (trophy.advancement == null && t.hours() >= trophy.hours && store.unlock(trophy) == null)
                    changed |= store.unlock(trophy, System.currentTimeMillis(), "");
            }
            if (changed) store.save();
        }, Util.ioPool());
    }

    private static boolean readAdvancements(Path file, String world, Store store) throws Exception {
        if (!Files.isRegularFile(file)) return false;
        boolean changed = false;
        try (Reader r = Files.newBufferedReader(file)) {
            JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
            for (Trophy t : Trophy.values()) {
                if (t.advancement == null || !(root.get("minecraft:" + t.advancement) instanceof JsonObject adv)) continue;
                if (!adv.has("done") || !adv.get("done").getAsBoolean()) continue;
                long first = 0;
                if (adv.get("criteria") instanceof JsonObject criteria) {
                    for (Map.Entry<String, JsonElement> c : criteria.entrySet()) {
                        try {
                            long time = OffsetDateTime.parse(c.getValue().getAsString(), DATE).toInstant().toEpochMilli();
                            if (first == 0 || time < first) first = time;
                        } catch (Exception ignored) {
                            // unknown date format, the trophy still counts
                        }
                    }
                }
                changed |= store.unlock(t, first, world);
            }
        }
        return changed;
    }

    private static JsonObject readStats(Path file) throws Exception {
        if (!Files.isRegularFile(file)) return null;
        try (Reader r = Files.newBufferedReader(file)) {
            return JsonParser.parseReader(r).getAsJsonObject().getAsJsonObject("stats");
        }
    }

    private static long stat(JsonObject stats, String group, String key) {
        if (stats == null || !(stats.get("minecraft:" + group) instanceof JsonObject g)) return 0;
        JsonElement v = g.get("minecraft:" + key);
        return v == null ? 0 : v.getAsLong();
    }
}

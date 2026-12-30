package de.keckskruemmel.stube.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import de.keckskruemmel.stube.StubeClient;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** Everything Stube remembers. Lives in config/stube, nothing leaves the computer. */
public final class Store {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("stube");
    private static Store instance;

    public static final class Place {
        public float x, z, yaw;
        public Place() {}
        public Place(float x, float z, float yaw) { this.x = x; this.z = z; this.yaw = yaw; }
        public void set(Place o) { x = o.x; z = o.z; yaw = o.yaw; }
        public Place copy() { return new Place(x, z, yaw); }
    }

    public static final class Unlock {
        public long time;
        public String where;
        public boolean seen;
    }

    public boolean enabled = true;
    /** Whether the other menus are shown inside the room as well. */
    public boolean menus = true;
    /** 0 = off, 1 = light, 2 = full */
    public int shader = 2;
    /** Lowers the quality by itself when the menu stutters. */
    public boolean autoQuality = true;
    public int wall, floor, sofa;
    /** 0 = real time, 1 = day, 2 = evening, 3 = night */
    public int light;
    public Map<String, Place> furniture = new LinkedHashMap<>();
    public Map<String, Unlock> trophies = new TreeMap<>();
    /** Screenshots that were picked for a frame, empty means the newest. */
    public java.util.List<String> pictures = new java.util.ArrayList<>();
    public long multiplayerSeconds;
    /** Highest values seen per save: seconds, diamonds, dragons, deaths. Deleted worlds keep counting. */
    public Map<String, long[]> worlds = new TreeMap<>();

    public static synchronized Store get() {
        if (instance == null) instance = load();
        return instance;
    }

    private static Store load() {
        Path file = DIR.resolve("room.json");
        try {
            if (Files.exists(file)) {
                Store s = GSON.fromJson(Files.readString(file), Store.class);
                if (s != null) {
                    if (s.furniture == null) s.furniture = new LinkedHashMap<>();
                    if (s.trophies == null) s.trophies = new TreeMap<>();
                    if (s.pictures == null) s.pictures = new java.util.ArrayList<>();
                    s.pictures.replaceAll(v -> v == null ? "" : v);
                    if (s.worlds == null) s.worlds = new TreeMap<>();
                    s.worlds.values().removeIf(v -> v == null || v.length != 4);
                    s.furniture.values().removeIf(java.util.Objects::isNull);
                    s.trophies.values().removeIf(java.util.Objects::isNull);
                    return s;
                }
            }
        } catch (Exception e) {
            StubeClient.LOG.warn("Could not read {}, keeping a copy and starting fresh", file, e);
            try { Files.move(file, DIR.resolve("room.broken.json"), StandardCopyOption.REPLACE_EXISTING); } catch (Exception ignored) {}
        }
        return new Store();
    }

    public synchronized void save() {
        try {
            Files.createDirectories(DIR);
            Path tmp = DIR.resolve("room.json.tmp");
            Files.writeString(tmp, GSON.toJson(this));
            Files.move(tmp, DIR.resolve("room.json"), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            StubeClient.LOG.warn("Could not save the room", e);
        }
    }

    public synchronized void put(String id, Place place) { furniture.put(id, place); }

    /** Keeps the earliest date. Returns true if something changed. */
    public synchronized boolean unlock(Trophy trophy, long time, String where) {
        // Servers can send any date they like.
        if (time < 1_240_000_000_000L || time > System.currentTimeMillis() + 86_400_000L) time = 0;
        Unlock u = trophies.get(trophy.key());
        if (u == null) {
            u = new Unlock();
            u.time = time;
            u.where = where;
            trophies.put(trophy.key(), u);
            return true;
        }
        if (time > 0 && (u.time == 0 || time < u.time)) {
            u.time = time;
            u.where = where;
            return true;
        }
        return false;
    }

    public synchronized Unlock unlock(Trophy trophy) { return trophies.get(trophy.key()); }
}

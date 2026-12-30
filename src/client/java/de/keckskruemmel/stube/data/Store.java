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
        public Place copy() { return new Place(x, z, yaw); }
    }

    public static final class Unlock {
        public long time;
        public String where;
        public boolean seen;
    }

    public boolean enabled = true;
    public boolean supersampling = true;
    public int wall, floor, sofa;
    /** 0 = real time, 1 = day, 2 = evening, 3 = night */
    public int light;
    public Map<String, Place> furniture = new LinkedHashMap<>();
    public Map<String, Unlock> trophies = new TreeMap<>();
    public long multiplayerSeconds;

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

    /** Keeps the earliest date. Returns true if something changed. */
    public synchronized boolean unlock(Trophy trophy, long time, String where) {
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

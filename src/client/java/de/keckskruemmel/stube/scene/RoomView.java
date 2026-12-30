package de.keckskruemmel.stube.scene;

import de.keckskruemmel.stube.data.RoomCode;
import de.keckskruemmel.stube.data.Store;
import de.keckskruemmel.stube.data.Trophy;
import de.keckskruemmel.stube.data.TrophyTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

import java.util.LinkedHashMap;
import java.util.Map;

/** What the room should look like right now: your own data, or the room of a friend. */
public final class RoomView {
    public static final Map<String, Store.Place> DEFAULTS = new LinkedHashMap<>();

    static {
        DEFAULTS.put("rug", new Store.Place(4.55f, 4.35f, 0));
        DEFAULTS.put("sofa", new Store.Place(6.15f, 3.7f, -32));
        DEFAULTS.put("table", new Store.Place(4.3f, 4.65f, -12));
        DEFAULTS.put("vitrine", new Store.Place(0.65f, 2.45f, 80));
        DEFAULTS.put("lamp", new Store.Place(6.72f, 1.35f, 0));
        DEFAULTS.put("plant", new Store.Place(2.25f, 0.55f, 0));
        DEFAULTS.put("aquarium", new Store.Place(7.25f, 0.5f, 0));
        DEFAULTS.put("jukebox", new Store.Place(2.95f, 1.45f, 14));
        DEFAULTS.put("armor", new Store.Place(8.26f, 1.28f, -28));
        DEFAULTS.put("bed", new Store.Place(8.24f, 5.47f, 0));
        DEFAULTS.put("cup", new Store.Place(1.02f, 4.05f, 40));
        DEFAULTS.put("cushion", new Store.Place(2.35f, 4.3f, 24));
    }

    public final Map<String, Store.Place> furniture = new LinkedHashMap<>();
    public int wall, floor, sofa, light, hours;
    public String visiting;
    private Map<String, Long> foreign;
    /** While the time lapse runs, only trophies up to this moment exist. */
    public long until = Long.MAX_VALUE;

    public static RoomView own() {
        Store s = Store.get();
        RoomView v = new RoomView();
        v.wall = s.wall; v.floor = s.floor; v.sofa = s.sofa; v.light = s.light;
        v.hours = TrophyTracker.totals.hours();
        v.fill(s.furniture);
        return v;
    }

    public static RoomView of(RoomCode code) {
        RoomView v = new RoomView();
        v.wall = code.wall; v.floor = code.floor; v.sofa = code.sofa; v.light = Store.get().light;
        v.hours = code.hours;
        v.visiting = code.owner;
        v.foreign = code.trophies;
        v.fill(code.furniture);
        return v;
    }

    public static Store.Place saved(String id) {
        Store.Place p = Store.get().furniture.get(id);
        return p != null ? p : DEFAULTS.get(id);
    }

    private void fill(Map<String, Store.Place> from) {
        DEFAULTS.forEach((id, def) -> {
            Store.Place p = from.getOrDefault(id, def).copy();
            p.x = Mth.clamp(p.x, 0.2f, Room.W - 0.2f);
            p.z = Mth.clamp(p.z, 0.2f, Room.D - 0.2f);
            p.yaw = Mth.wrapDegrees(p.yaw);
            furniture.put(id, p);
        });
    }

    public boolean has(Trophy t) {
        if (visiting != null) return foreign.containsKey(t.key());
        Store.Unlock u = Store.get().unlock(t);
        return u != null && u.time <= until;
    }

    public long time(Trophy t) {
        if (visiting != null) return foreign.getOrDefault(t.key(), 0L);
        Store.Unlock u = Store.get().unlock(t);
        return u == null ? 0 : u.time;
    }

    public String where(Trophy t) {
        Store.Unlock u = visiting != null ? null : Store.get().unlock(t);
        return u == null || u.where == null ? "" : u.where;
    }

    public boolean isNew(Trophy t) {
        Store.Unlock u = visiting != null ? null : Store.get().unlock(t);
        return u != null && !u.seen && until == Long.MAX_VALUE;
    }

    public int count() {
        int n = 0;
        for (Trophy t : Trophy.values()) if (has(t)) n++;
        return n;
    }

    public static RoomCode export() {
        Store s = Store.get();
        RoomCode c = new RoomCode();
        c.owner = Minecraft.getInstance().getUser().getName();
        c.wall = s.wall; c.floor = s.floor; c.sofa = s.sofa;
        c.hours = TrophyTracker.totals.hours();
        c.furniture.putAll(own().furniture);
        for (Trophy t : Trophy.values()) if (s.unlock(t) != null) c.trophies.put(t.key(), s.unlock(t).time);
        return c;
    }
}

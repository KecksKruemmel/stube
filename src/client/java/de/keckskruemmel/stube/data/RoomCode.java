package de.keckskruemmel.stube.data;

import com.google.gson.Gson;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** A room as text to paste to friends. Never contains server addresses or world names. */
public final class RoomCode {
    private static final String PREFIX = "STUBE1:";
    private static final int MAX_BYTES = 64 * 1024;
    private static final Gson GSON = new Gson();

    public String owner = "";
    public int wall, floor, sofa, hours;
    public Map<String, Store.Place> furniture = new LinkedHashMap<>();
    public Map<String, Long> trophies = new LinkedHashMap<>();

    public static String encode(RoomCode room) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
                gz.write(GSON.toJson(room).getBytes(StandardCharsets.UTF_8));
            }
            return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Returns null for anything that is not a valid room. The text comes from strangers, so every value is checked. */
    public static RoomCode decode(String text) {
        try {
            text = text == null ? "" : text.strip();
            if (!text.startsWith(PREFIX) || text.length() > MAX_BYTES) return null;
            byte[] packed = Base64.getUrlDecoder().decode(text.substring(PREFIX.length()));
            byte[] json;
            try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(packed))) {
                json = gz.readNBytes(MAX_BYTES + 1);
            }
            if (json.length > MAX_BYTES) return null;
            RoomCode r = GSON.fromJson(new String(json, StandardCharsets.UTF_8), RoomCode.class);
            if (r == null || r.owner == null || !r.owner.matches("[A-Za-z0-9_]{1,16}")) return null;
            if (r.furniture == null) r.furniture = new LinkedHashMap<>();
            if (r.trophies == null) r.trophies = new LinkedHashMap<>();
            r.furniture.values().removeIf(p -> p == null || !Float.isFinite(p.x) || !Float.isFinite(p.z) || !Float.isFinite(p.yaw));
            r.trophies.values().removeIf(java.util.Objects::isNull);
            r.hours = Math.clamp(r.hours, 0, 200_000);
            return r;
        } catch (Exception e) {
            return null;
        }
    }
}

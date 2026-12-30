package de.keckskruemmel.stube.scene;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** The light outside follows the clock of the computer. */
public enum Daylight {
    DAY, EVENING, NIGHT;

    public static Daylight now(int setting) {
        if (setting >= 1 && setting <= 3) return values()[setting - 1];
        LocalDateTime t = LocalDateTime.now();
        double h = t.getHour() + t.getMinute() / 60.0, season = Math.cos((t.getDayOfYear() + 10) / 365.0 * Math.PI * 2);
        double rise = 6.6 + 1.6 * season, set = 18.7 - 2.3 * season;
        if (h > rise + 1 && h < set - 1) return DAY;
        return h > rise - 0.5 && h < set + 0.7 ? EVENING : NIGHT;
    }

    public static boolean sleepTime() {
        int h = LocalDateTime.now().getHour();
        return h >= 23 || h < 6;
    }

    public static boolean winter() {
        int m = LocalDateTime.now().getMonthValue();
        return m == 12 || m <= 2;
    }

    /** Only used by the automated screenshots. */
    public static boolean NEW_YEAR_PREVIEW = false;

    public static boolean newYear() {
        if (NEW_YEAR_PREVIEW) return true;
        LocalDateTime t = LocalDateTime.now();
        return t.getMonthValue() == 12 && t.getDayOfMonth() == 31 || t.getMonthValue() == 1 && t.getDayOfMonth() == 1;
    }

    public Baker.Setup setup(RoomView view) {
        List<Baker.Light> l = new ArrayList<>();
        var lamp = view.furniture.get("lamp");
        var vitrine = view.furniture.get("vitrine");
        float k = switch (this) { case DAY -> 0.3f; case EVENING -> 0.85f; case NIGHT -> 1; };
        l.add(new Baker.Light(3.05f, 3.32f, 4.3f, 2.5f * k, 1.8f * k, 1.08f * k, 0.14f));
        l.add(new Baker.Light(lamp.x, 1.95f, lamp.z, 1.45f * k, 0.95f * k, 0.5f * k, 0.1f));
        l.add(new Baker.Light(8.05f, 0.5f, 3.2f, 1.9f * (0.4f + 0.6f * k), 0.85f * (0.4f + 0.6f * k), 0.28f * (0.4f + 0.6f * k), 0.12f));
        double a = Math.toRadians(vitrine.yaw);
        l.add(new Baker.Light(vitrine.x + (float) Math.sin(a) * 0.12f, 1.78f, vitrine.z + (float) Math.cos(a) * 0.12f, 0.55f, 0.5f, 0.42f, 0.1f));
        switch (this) {
            case DAY -> l.add(new Baker.Light(7.55f, 2.15f, 0.3f, 2.6f, 2.75f, 3.0f, 0.4f));
            case EVENING -> l.add(new Baker.Light(7.55f, 2.15f, 0.3f, 1.2f, 0.75f, 0.6f, 0.4f));
            case NIGHT -> l.add(new Baker.Light(7.55f, 2.15f, 0.3f, 0.22f, 0.3f, 0.55f, 0.4f));
        }
        return switch (this) {
            case DAY -> new Baker.Setup(new float[]{0.52f, 0.54f, 0.58f}, l, dir(0.30f, 0.52f, -0.80f), new float[]{3.6f, 3.1f, 2.3f});
            case EVENING -> new Baker.Setup(new float[]{0.30f, 0.25f, 0.27f}, l, dir(0.33f, 0.36f, -0.87f), new float[]{2.3f, 1.1f, 0.45f});
            case NIGHT -> new Baker.Setup(new float[]{0.17f, 0.165f, 0.225f}, l, dir(0.30f, 0.5f, -0.80f), new float[]{0.2f, 0.28f, 0.5f});
        };
    }

    /** Strength of the light on items that hang in the open room. */
    public float items() { return switch (this) { case DAY -> 1; case EVENING -> 0.8f; case NIGHT -> 0.62f; }; }

    public float[] figure() {
        return switch (this) {
            case DAY -> new float[]{1, 0.98f, 0.95f};
            case EVENING -> new float[]{1, 0.88f, 0.76f};
            case NIGHT -> new float[]{0.95f, 0.82f, 0.68f};
        };
    }

    private static float[] dir(float x, float y, float z) {
        float n = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[]{x / n, y / n, z / n};
    }
}

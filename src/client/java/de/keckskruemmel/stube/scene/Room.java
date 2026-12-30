package de.keckskruemmel.stube.scene;

import de.keckskruemmel.stube.data.Store;
import de.keckskruemmel.stube.data.Trophy;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Builds all geometry for one state of the room. Units are blocks, the back wall is at z = 0. */
public final class Room {
    public static final float W = 9, H = 4.2f, D = 8;
    private static final float DEEP = 10;

    public record Style(String id, String sprite, int rgb) {}

    public static final Style[] WALLS = {
        new Style("sage", "white_concrete_powder", 0x93A98A), new Style("cream", "white_concrete_powder", 0xE2CFA8),
        new Style("terracotta", "white_concrete_powder", 0xC67F61), new Style("night", "white_concrete_powder", 0x566C94),
        new Style("plum", "white_concrete_powder", 0x86607F), new Style("stone", "stone_bricks", 0xFFFFFF)
    };
    public static final Style[] FLOORS = {
        new Style("spruce", "spruce_planks", 0xFFFFFF), new Style("oak", "oak_planks", 0xFFFFFF), new Style("dark_oak", "dark_oak_planks", 0xFFFFFF),
        new Style("cherry", "cherry_planks", 0xFFFFFF), new Style("pale_oak", "pale_oak_planks", 0xFFFFFF), new Style("tuff", "polished_tuff", 0xFFFFFF)
    };
    public static final Style[] SOFAS = {
        new Style("orange", "orange_wool", 0xE8D8D0), new Style("red", "red_wool", 0xFFFFFF), new Style("green", "green_wool", 0xFFFFFF),
        new Style("blue", "blue_wool", 0xFFFFFF), new Style("yellow", "yellow_wool", 0xFFFFFF), new Style("purple", "purple_wool", 0xFFFFFF),
        new Style("gray", "light_gray_wool", 0xFFFFFF), new Style("black", "gray_wool", 0xFFFFFF)
    };

    /** An item model standing or hanging somewhere, in the local space of a prop. */
    public static final class Spot {
        public final Prop prop;
        public final Trophy trophy;
        public final ItemStack stack;
        public final float x, y, z, yaw, roll, scale;
        public final boolean spins;
        public final ItemStackRenderState state = new ItemStackRenderState();

        Spot(Prop prop, Trophy trophy, Item item, float x, float y, float z, float yaw, float roll, float scale, boolean spins) {
            this.prop = prop; this.trophy = trophy; this.stack = new ItemStack(item);
            this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.roll = roll; this.scale = scale; this.spins = spins;
        }
    }

    /** Something the mouse can point at. */
    public record Target(String id, Prop prop, Trophy trophy, float[] box) {}

    public static final int COLS = 4, ROWS = 2;
    public static final float SHELF_X = 2.72f, CELL_W = 0.94f, CELL_H = 0.96f, CELL_Y = 0.86f, SHELF_DEPTH = 0.86f;

    public final RoomView view;
    public final Daylight daylight;
    public final List<Prop> props = new ArrayList<>();
    public final Map<String, Prop> byId = new LinkedHashMap<>();
    public final List<Spot> spots = new ArrayList<>();
    public final List<Target> targets = new ArrayList<>();

    public Room(RoomView view, Daylight daylight) {
        this.view = view;
        this.daylight = daylight;
        shell();
        scenery();
        shelf();
        door();
        fireplace();
        frames();
        trophyWall();
        rug();
        sofa();
        table();
        vitrine();
        lamp();
        plant();
        if (view.has(Trophy.FISH)) aquarium();
        if (view.has(Trophy.JUKEBOX)) jukebox();
        if (view.has(Trophy.NETHERITE)) armor();
        if (view.has(Trophy.BED)) bed();
        if (view.has(Trophy.CUP)) cup();
        if (view.has(Trophy.PET)) cushion();
    }

    private static String b(String s) { return "block/" + s; }
    private static Style pick(Style[] a, int i) { return a[Math.floorMod(i, a.length)]; }

    private static final float[][] BLOCKED = {{SHELF_X - 0.08f, 0, SHELF_X + COLS * CELL_W + 0.08f, SHELF_DEPTH + 0.01f, 0}, {7.85f, 2.08f, W, 4.32f, 0}, {0.28f, 0, 1.98f, 0.17f, 0}, {6.57f, 0, 8.8f, 0.2f, 1.2f}};

    /** Keeps furniture inside the walls and out of shelf, fireplace, door and curtains. */
    public static void fit(Prop p) {
        double a = Math.toRadians(p.place.yaw), c = Math.abs(Math.cos(a)), s = Math.abs(Math.sin(a));
        float hw = p.halfW, hd = p.halfD;
        switch (p.id) { case "armor" -> hw = 0.63f; case "cushion" -> hd = 0.8f; case "plant" -> hw = hd = 0.25f; case "sofa" -> hd = 0.6f; case "rug" -> hw = 1.84f; default -> {} }
        float ex = (float) (hw * c + hd * s), ez = (float) (hw * s + hd * c);
        for (int round = 0; round < 3; round++) {
            p.place.x = Math.clamp(p.place.x, Math.min(ex + 0.1f, W / 2), Math.max(W - ex - 0.1f, W / 2));
            p.place.z = Math.clamp(p.place.z, Math.min(ez + 0.1f, D / 2), Math.max(D - ez - 0.1f, D / 2));
            for (float[] r : BLOCKED) {
                if (p.height < r[4]) continue;
                float px = Math.min(p.place.x + ex - r[0], r[2] - p.place.x + ex), pz = r[3] - (p.place.z - ez), pz2 = p.place.z + ez - r[1];
                if (px <= 0 || pz <= 0 || pz2 <= 0) continue;
                boolean fire = r[1] > 0;
                if (fire) {
                    float left = p.place.x + ex - r[0];
                    if (left <= Math.min(pz, pz2)) p.place.x -= left;
                    else if (pz <= pz2) p.place.z += pz;
                    else p.place.z -= pz2;
                } else p.place.z += pz;
            }
        }
    }

    private Prop fixed(String id, Geo g) {
        Prop p = new Prop(id, g, false, new Store.Place(0, 0, 0), 0, 0, 0);
        props.add(p);
        byId.put(id, p);
        return p;
    }

    private Prop movable(String id, Geo g, float halfW, float height, float halfD, Trophy trophy) {
        Prop p = new Prop(id, g, true, view.furniture.get(id), halfW, height, halfD);
        props.add(p);
        byId.put(id, p);
        targets.add(new Target(id, p, trophy, new float[]{-halfW, 0, -halfD, halfW, height, halfD}));
        return p;
    }

    private void shell() {
        Style wall = pick(WALLS, view.wall), floor = pick(FLOORS, view.floor);
        String trim = b("dark_oak_planks"), panel = b("spruce_planks"), log = b("stripped_dark_oak_log");
        Geo g = new Geo().step(0.25f);
        g.box(b(floor.sprite), floor.rgb, 0, -0.2, 0, W, 0, DEEP, Geo.UP);
        g.occluders.add(new float[]{-1, -0.3f, -0.3f, W + 1, 0, DEEP});
        g.step(0.5f);
        g.box(b("spruce_planks"), 0xC8B8A8, 0, H, 0, W, H + 0.2, DEEP, Geo.DOWN);
        g.occluders.add(new float[]{-1, H, -0.3f, W + 1, H + 0.3f, DEEP});
        for (int i = 0; i < 5; i++) g.box(log, 0xD8C8B8, 0.9 + i * 1.8 - 0.13, H - 0.24, 0, 0.9 + i * 1.8 + 0.13, H, DEEP, Geo.DOWN | Geo.EAST | Geo.WEST);

        double wx0 = 6.75, wx1 = 8.35, wy0 = 1.3, wy1 = 3.05;
        String ws = b(wall.sprite);
        g.step(0.25f);
        g.box(ws, wall.rgb, 0, 0, -0.3, wx0, H, 0, Geo.SOUTH);
        g.box(ws, wall.rgb, wx1, 0, -0.3, W, H, 0, Geo.SOUTH);
        g.box(ws, wall.rgb, wx0, 0, -0.3, wx1, wy0, 0, Geo.SOUTH);
        g.box(ws, wall.rgb, wx0, wy1, -0.3, wx1, H, 0, Geo.SOUTH);
        g.box(ws, wall.rgb, -0.3, 0, 0, 0, H, DEEP, Geo.EAST);
        g.box(ws, wall.rgb, W, 0, 0, W + 0.3, H, DEEP, Geo.WEST);

        // Wooden panelling, skirting and rail around the room
        g.box(panel, 0xD6C6B6, 2.0, 0, 0, W, 1.0, 0.05, Geo.SOUTH | Geo.UP);
        g.box(panel, 0xD6C6B6, 0, 0, 0, 0.05, 1.0, DEEP, Geo.EAST | Geo.UP);
        g.box(panel, 0xD6C6B6, W - 0.05, 0, 0, W, 1.0, DEEP, Geo.WEST | Geo.UP);
        for (double y : new double[]{0, 0.98}) {
            double h = y == 0 ? 0.14 : 0.08, d = 0.09;
            g.box(trim, 0xFFFFFF, 1.95, y, 0, W, y + h, d);
            g.box(trim, 0xFFFFFF, 0, y, 0, d, y + h, DEEP);
            g.box(trim, 0xFFFFFF, W - d, y, 0, W, y + h, DEEP);
        }
        for (double x = 2.0; x < W; x += 1.0) g.box(trim, 0xFFFFFF, x - 0.04, 0, 0, x + 0.04, 1.0, 0.075, Geo.SOUTH | Geo.EAST | Geo.WEST);
        for (double z = 1.0; z < DEEP; z += 1.0) {
            g.box(trim, 0xFFFFFF, 0, 0, z - 0.04, 0.075, 1.0, z + 0.04, Geo.EAST | Geo.NORTH | Geo.SOUTH);
            g.box(trim, 0xFFFFFF, W - 0.075, 0, z - 0.04, W, 1.0, z + 0.04, Geo.WEST | Geo.NORTH | Geo.SOUTH);
        }
        g.box(trim, 0xFFFFFF, 0, H - 0.12, 0, W, H, 0.1, Geo.SOUTH | Geo.DOWN);

        // Window
        double f = 0.09;
        g.box(trim, 0xFFFFFF, wx0 - f, wy0 - f, -0.3, wx0, wy1 + f, 0.06);
        g.box(trim, 0xFFFFFF, wx1, wy0 - f, -0.3, wx1 + f, wy1 + f, 0.06);
        g.box(trim, 0xFFFFFF, wx0, wy1, -0.3, wx1, wy1 + f, 0.06);
        g.box(trim, 0xFFFFFF, wx0 - 0.15, wy0 - f, -0.3, wx1 + 0.15, wy0, 0.2);
        double mx = (wx0 + wx1) / 2, my = 2.35;
        g.box(trim, 0xFFFFFF, mx - 0.035, wy0, -0.2, mx + 0.035, wy1, -0.12);
        g.box(trim, 0xFFFFFF, wx0, my - 0.035, -0.2, wx1, my + 0.035, -0.12);
        // Curtains with folds
        g.box(log, 0xFFFFFF, wx0 - 0.18, 3.3, 0.1, wx1 + 0.45, 3.36, 0.16);
        String cloth = b(pick(SOFAS, view.sofa).sprite);
        int cc = pick(SOFAS, view.sofa).rgb;
        for (int side = 0; side < 2; side++) for (int i = 0; i < 4; i++) {
            // The left one is narrower, the shelf needs the space.
            double fw = side == 0 ? 0.055 : 0.11, x = side == 0 ? wx0 - 0.18 + i * fw : wx1 + 0.4 - (i + 1) * fw;
            g.box(cloth, cc, x, 1.31, (i & 1) == 0 ? 0.08 : 0.11, x + fw, 3.32, (i & 1) == 0 ? 0.15 : 0.2);
        }

        // Ceiling lantern
        g.box(b("dark_oak_planks"), 0x776655, 3.03, 3.55, 4.28, 3.07, H, 4.32);
        g.shadow(false).step(0.5f);
        g.box(trim, 0xFFFFFF, 2.85, 3.5, 4.1, 3.25, 3.56, 4.5).box(trim, 0xFFFFFF, 2.87, 3.12, 4.12, 3.23, 3.16, 4.48);
        for (int i = 0; i < 4; i++) {
            double x = (i & 1) == 0 ? 2.87 : 3.19, z = (i & 2) == 0 ? 4.12 : 4.44;
            g.box(trim, 0xFFFFFF, x, 3.16, z, x + 0.04, 3.5, z + 0.04);
        }
        g.glow(1).stretch(true).box(b("shroomlight"), 0xFFE9B8, 2.94, 3.18, 4.19, 3.16, 3.46, 4.41);
        fixed("shell", g);
        targets.add(new Target("window", byId.get("shell"), null, new float[]{6.75f, 1.3f, -0.1f, 8.35f, 3.05f, 0.02f}));
    }

    private void scenery() {
        boolean snow = Daylight.winter();
        int[][] sky = switch (daylight) {
            case DAY -> new int[][]{{0x6FA8E8}, {0x86B8EE}, {0xA5CCF3}, {0xC9E1F7}};
            case EVENING -> new int[][]{{0x3F3A6B}, {0x7A4A7A}, {0xD9705A}, {0xF6B266}};
            case NIGHT -> new int[][]{{0x070B1D}, {0x0B1230}, {0x121C42}, {0x1D2A58}};
        };
        Geo g = new Geo().shadow(false).glow(1).step(100).stretch(true);
        String white = b("white_concrete");
        for (int i = 0; i < 12; i++) {
            float t = (11 - i) / 11f * 3;
            int a = Math.min(2, (int) t);
            g.box(white, mix(sky[a][0], sky[a + 1][0], t - a), -2, i * 0.65 - 1, -14.1, 18, (i + 1) * 0.65 - 1, -14, Geo.SOUTH);
        }
        Random r = new Random(7);
        if (daylight == Daylight.NIGHT) for (int i = 0; i < 90; i++) {
            double x = 3 + r.nextDouble() * 9, y = 1.6 + r.nextDouble() * 4.6, s = 0.02 + r.nextDouble() * 0.03;
            g.box(white, r.nextInt(4) == 0 ? 0xBFD4FF : 0xFFF6E0, x, y, -13.9, x + s, y + s, -13.88, Geo.SOUTH);
        }
        switch (daylight) {
            case DAY -> g.box(white, 0xFFF7D0, 8.6, 3.4, -13.8, 9.5, 4.3, -13.7, Geo.SOUTH);
            case EVENING -> g.box(white, 0xFFD27A, 7.5, 1.35, -13.8, 8.5, 2.35, -13.7, Geo.SOUTH);
            case NIGHT -> {
                g.box(white, 0xEEF2FF, 8.5, 3.3, -13.8, 9.2, 4.0, -13.7, Geo.SOUTH);
                g.box(white, 0xC9D2EA, 8.62, 3.7, -13.69, 8.8, 3.86, -13.68, Geo.SOUTH).box(white, 0xC9D2EA, 8.95, 3.42, -13.69, 9.08, 3.55, -13.68, Geo.SOUTH);
            }
        }
        float k = switch (daylight) { case DAY -> 1f; case EVENING -> 0.62f; case NIGHT -> 0.3f; };
        g.step(1).stretch(false);
        String ground = b(snow ? "snow" : "grass_block_top");
        int tint = snow ? 0xE8F0FF : 0x7FB24F;
        for (int row = 0; row < 3; row++) for (int x = 1; x < 14; x++) {
            double z = -12 + row * 3.2, h = (row == 0 ? 1.2 : row == 1 ? 0.55 : -0.1) + Math.round(Math.sin(x * 0.9 + row * 2) * 2) * 0.22;
            g.glow(k * (0.72f + row * 0.12f)).box(ground, tint, x, -3, z, x + 1, h, z + 1.4, Geo.UP | Geo.SOUTH);
            if (r.nextInt(3) == 0) {
                g.glow(k * 0.5f).box(b("spruce_log"), 0xFFFFFF, x + 0.42, h, z + 0.6, x + 0.58, h + 0.35, z + 0.76);
                for (int i = 0; i < 3; i++) {
                    double w = 0.46 - i * 0.14, y = h + 0.3 + i * 0.36;
                    g.glow(k * (0.5f + i * 0.08f)).box(b("spruce_leaves"), 0x5E9462, x + 0.5 - w, y, z + 0.68 - w, x + 0.5 + w, y + 0.36, z + 0.68 + w);
                    if (snow) g.glow(k * 0.95f).box(b("snow"), 0xF4F8FF, x + 0.5 - w, y + 0.36, z + 0.68 - w, x + 0.5 + w, y + 0.41, z + 0.68 + w);
                }
            }
        }
        fixed("scenery", g);
    }

    private static int mix(int a, int b, float t) {
        int r = 0;
        for (int s = 0; s <= 16; s += 8) r |= (int) ((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t) << s;
        return r;
    }

    private void shelf() {
        String wood = b("dark_oak_planks"), log = b("stripped_dark_oak_log"), back = b("spruce_planks");
        float x0 = SHELF_X, x1 = SHELF_X + COLS * CELL_W, top = CELL_Y + ROWS * CELL_H;
        Geo g = new Geo().step(0.25f);
        g.box(back, 0xB8A490, x0, 0, 0.05, x1, top, 0.1, Geo.SOUTH);
        g.box(wood, 0xFFFFFF, x0 - 0.08, 0, 0, x0, top + 0.07, SHELF_DEPTH).box(wood, 0xFFFFFF, x1, 0, 0, x1 + 0.08, top + 0.07, SHELF_DEPTH);
        for (int c = 1; c < COLS; c++) g.box(wood, 0xFFFFFF, x0 + c * CELL_W - 0.025, CELL_Y, 0.1, x0 + c * CELL_W + 0.025, top, SHELF_DEPTH - 0.02);
        for (int r = 0; r <= ROWS; r++) g.box(log, 0xE6D6C6, x0, CELL_Y + r * CELL_H - 0.035, 0.05, x1, CELL_Y + r * CELL_H + 0.035, SHELF_DEPTH + 0.01);
        g.box(wood, 0xFFFFFF, x0, 0, 0.05, x1, 0.08, SHELF_DEPTH);
        // Book row
        Random r = new Random(3);
        int[] covers = {0x8E3B32, 0x3F6A4C, 0x39537F, 0xB08A3C, 0x6B4470, 0x9A5B33, 0x2F6E73, 0xC9B48A};
        double x = x0 + 0.03;
        while (x < x1 - 0.08) {
            double w = 0.05 + r.nextInt(4) * 0.018, h = 0.42 + r.nextInt(5) * 0.055, z = 0.62 + r.nextInt(3) * 0.03;
            if (r.nextInt(13) == 0) { x += 0.12; continue; }
            int col = covers[r.nextInt(covers.length)];
            g.box(b("white_wool"), col, x, 0.08, 0.3, x + w, 0.08 + h, z, Geo.SOUTH | Geo.UP | Geo.EAST | Geo.WEST);
            g.shadow(false).box(b("gold_block"), 0xE8D8A8, x + 0.005, 0.08 + h * 0.72, z, x + w - 0.005, 0.08 + h * 0.78, z + 0.003, Geo.SOUTH).shadow(true);
            x += w + 0.006;
        }
        // A thin strip of light in every compartment
        g.shadow(false).glow(1);
        for (int c = 0; c < COLS; c++) for (int row = 0; row < ROWS; row++) {
            double cx = x0 + (c + 0.5) * CELL_W, y = CELL_Y + (row + 1) * CELL_H - 0.055;
            g.box(b("white_concrete"), 0xFFE2AE, cx - 0.3, y, SHELF_DEPTH - 0.08, cx + 0.3, y + 0.02, SHELF_DEPTH - 0.05);
        }
        Prop p = fixed("shelf", g);
        for (int i = 0; i < COLS * ROWS; i++) {
            float cx = x0 + (i % COLS) * CELL_W, cy = CELL_Y + (ROWS - 1 - i / COLS) * CELL_H;
            targets.add(new Target("world:" + i, p, null, new float[]{cx + 0.03f, cy + 0.03f, 0.1f, cx + CELL_W - 0.03f, cy + CELL_H - 0.03f, SHELF_DEPTH}));
        }
        targets.add(new Target("books", p, null, new float[]{x0, 0.05f, 0.1f, x1, CELL_Y - 0.04f, SHELF_DEPTH}));

        if (view.has(Trophy.DRAGON)) spots.add(new Spot(p, Trophy.DRAGON, Items.DRAGON_HEAD, 4.6f, 2.955f, 0.5f, 0, 0, 1.1f, false));
        targets.add(new Target("dragon", p, Trophy.DRAGON, new float[]{4.15f, 2.65f, 0.05f, 5.05f, 3.65f, 1.74f}));
    }

    private void door() {
        String wood = b("spruce_planks"), dark = b("dark_oak_planks");
        Geo g = new Geo().step(0.25f);
        g.box(dark, 0xFFFFFF, 0.28, 0, 0, 0.42, 2.72, 0.14).box(dark, 0xFFFFFF, 1.84, 0, 0, 1.98, 2.72, 0.14).box(dark, 0xFFFFFF, 0.28, 2.58, 0, 1.98, 2.76, 0.17);
        g.box(wood, 0xE9D9C4, 0.42, 0, 0, 1.84, 2.58, 0.07, Geo.SOUTH);
        for (double y : new double[]{0.02, 2.44}) g.box(dark, 0xFFFFFF, 0.42, y, 0.07, 1.84, y + 0.12, 0.1);
        g.box(b("gold_block"), 0xFFFFFF, 1.68, 1.02, 0.07, 1.77, 1.11, 0.17);
        Prop p = fixed("door", g);
        for (int i = 0; i < 6; i++) {
            float[] c = poster(i);
            targets.add(new Target("server:" + i, p, null, new float[]{c[0] - 0.29f, c[1] - 0.3f, 0.06f, c[0] + 0.29f, c[1] + 0.27f, 0.13f}));
        }
        targets.add(new Target("door", p, null, new float[]{0.42f, 0, 0, 1.84f, 2.58f, 0.05f}));
    }

    /** Centre x, y and tilt of a server poster on the door. */
    public static float[] poster(int i) {
        float[] tilt = {-3, 2, 2.5f, -2, -1.5f, 3};
        return new float[]{i % 2 == 0 ? 0.79f : 1.42f, 2.1f - (i / 2) * 0.64f, tilt[i]};
    }

    /** Centre x, y, z, yaw, width and height of the framed screenshots: over the door, beside the dragon, over the fire. */
    public static final float[][] FRAMES = {{1.13f, 3.3f, 0.03f, 0, 1.24f, 0.7f}, {3.38f, 3.36f, 0.03f, 0, 1.24f, 0.7f}, {5.82f, 3.36f, 0.03f, 0, 1.24f, 0.7f}, {8.52f, 2.62f, 3.2f, -90, 1.1f, 0.62f}};

    private void frames() {
        if (view.visiting != null) return;
        Prop p = byId.get("shell");
        for (int i = 0; i < FRAMES.length; i++) {
            float[] f = FRAMES[i];
            float w = f[4] / 2 + 0.05f, h = f[5] / 2 + 0.05f;
            targets.add(new Target("picture:" + i, p, null, f[3] == 0 ? new float[]{f[0] - w, f[1] - h, 0, f[0] + w, f[1] + h, 0.06f} : new float[]{f[0] - 0.03f, f[1] - h, f[2] - w, f[0] + 0.03f, f[1] + h, f[2] + w}));
        }
    }

    private void fireplace() {
        String brick = b("bricks"), stone = b("smooth_stone"), dark = b("dark_oak_planks");
        Geo g = new Geo().step(0.25f);
        g.box(brick, 0xE8DCD4, 8.3, 0, 2.2, W, 1.25, 2.62).box(brick, 0xE8DCD4, 8.3, 0, 3.78, W, 1.25, 4.2);
        g.box(brick, 0xE8DCD4, 8.3, 0.95, 2.62, W, 1.25, 3.78);
        g.box(brick, 0x6E6460, 8.88, 0, 2.62, W, 0.95, 3.78);
        g.box(brick, 0xE8DCD4, 8.55, 1.35, 2.55, W, H, 3.85);
        g.box(dark, 0xFFFFFF, 8.18, 1.25, 2.08, W, 1.35, 4.32);
        g.box(stone, 0xDDDDDD, 7.85, 0, 2.3, 8.3, 0.06, 4.1).box(stone, 0x888888, 8.3, 0, 2.62, 8.9, 0.05, 3.78);
        g.shadow(false).box(b("campfire_log_lit"), 0xFFFFFF, 8.42, 0.05, 2.9, 8.56, 0.19, 3.5).box(b("spruce_log"), 0xCCBBAA, 8.62, 0.05, 2.85, 8.76, 0.19, 3.55);
        g.box(b("spruce_log"), 0xCCBBAA, 8.52, 0.18, 3.0, 8.66, 0.31, 3.4);
        // Something small on the mantelpiece
        g.shadow(true).box(b("white_wool"), 0xF2EBDC, 8.42, 1.35, 4.02, 8.52, 1.58, 4.12);
        g.shadow(false).glow(1).box(b("white_concrete"), 0xFFC766, 8.455, 1.6, 4.055, 8.485, 1.68, 4.085).glow(0);
        if (view.has(Trophy.NETHER)) {
            String o = b("obsidian");
            double z = 2.62, x = 8.38, y = 1.35, u = 0.13;
            g.shadow(true);
            g.box(o, 0xD8D0F0, x, y, z, x + u, y + u, z + 4 * u).box(o, 0xD8D0F0, x, y + 4 * u, z, x + u, y + 5 * u, z + 4 * u);
            g.box(o, 0xD8D0F0, x, y + u, z, x + u, y + 4 * u, z + u).box(o, 0xD8D0F0, x, y + u, z + 3 * u, x + u, y + 4 * u, z + 4 * u);
            g.shadow(false).glow(1).stretch(true).box(b("nether_portal"), 0xFFFFFF, x + 0.05, y + u, z + u, x + 0.08, y + 4 * u, z + 3 * u, Geo.WEST | Geo.EAST).glow(0).stretch(false);
        }
        Prop p = fixed("fireplace", g);
        targets.add(new Target("portal", p, Trophy.NETHER, new float[]{8.3f, 1.35f, 2.55f, 8.6f, 2.05f, 3.2f}));
        targets.add(new Target("fire", p, null, new float[]{8.3f, 0, 2.62f, 8.9f, 0.95f, 3.78f}));
    }

    private void trophyWall() {
        String dark = b("dark_oak_planks"), wood = b("spruce_planks");
        Geo g = new Geo().step(0.25f);
        Trophy[] t = {Trophy.ELYTRA, Trophy.TRIDENT, Trophy.HERO};
        Item[] item = {Items.ELYTRA, Items.TRIDENT, Items.SHIELD};
        for (int i = 0; i < 3; i++) {
            double z = 0.72 + i * 1.08;
            g.box(wood, 0xE9D9C4, 0, 2.05, z - 0.42, 0.05, 3.25, z + 0.42);
            g.box(dark, 0xFFFFFF, 0, 1.97, z - 0.50, 0.09, 2.05, z + 0.50).box(dark, 0xFFFFFF, 0, 3.25, z - 0.50, 0.09, 3.33, z + 0.50);
            g.box(dark, 0xFFFFFF, 0, 2.05, z - 0.50, 0.09, 3.25, z - 0.42).box(dark, 0xFFFFFF, 0, 2.05, z + 0.42, 0.09, 3.25, z + 0.50);
            g.box(b("gold_block"), 0xFFFFFF, 0.05, 2.1, z - 0.14, 0.07, 2.17, z + 0.14);
        }
        Prop p = fixed("wall", g);
        for (int i = 0; i < 3; i++) {
            float z = 0.72f + i * 1.08f;
            if (view.has(t[i])) spots.add(new Spot(p, t[i], item[i], 0.12f, 2.68f, z, 90, 0, 0.85f, false));
            targets.add(new Target(t[i].key(), p, t[i], new float[]{0, 1.97f, z - 0.50f, 0.3f, 3.33f, z + 0.50f}));
        }
    }

    private void rug() {
        Geo g = new Geo().step(0.25f).shadow(false);
        double hw = 1.75, hd = 1.2;
        g.box(b("white_wool"), 0xE9DCC3, -hw, 0, -hd, hw, 0.03, hd);
        g.box(b("white_wool"), 0xB5533C, -hw + 0.12, 0.03, -hd + 0.12, hw - 0.12, 0.034, hd - 0.12, Geo.UP);
        g.box(b("white_wool"), 0xE9DCC3, -hw + 0.24, 0.034, -hd + 0.24, hw - 0.24, 0.038, hd - 0.24, Geo.UP);
        for (int i = 0; i < 5; i++) for (int j = 0; j < 3; j++) {
            double x = (i - 2) * 0.58, z = (j - 1) * 0.6;
            int c = (i + j) % 2 == 0 ? 0x3F6A6B : 0xD09A45;
            g.box(b("white_wool"), c, x - 0.19, 0.038, z - 0.07, x + 0.19, 0.042, z + 0.07, Geo.UP).box(b("white_wool"), c, x - 0.07, 0.038, z - 0.19, x + 0.07, 0.042, z + 0.19, Geo.UP);
        }
        for (int i = 0; i < 17; i++) for (int s = -1; s <= 1; s += 2) {
            double z = -hd + 0.07 + i * 0.145, x = s > 0 ? hw : -hw - 0.09;
            g.box(b("white_wool"), 0xE9DCC3, x, 0, z, x + 0.09, 0.015, z + 0.06, Geo.UP);
        }
        movable("rug", g, (float) hw, 0.05f, (float) hd, null);
    }

    private void sofa() {
        Style s = pick(SOFAS, view.sofa);
        String c = b(s.sprite), wood = b("dark_oak_planks");
        int rgb = s.rgb;
        Geo g = new Geo().step(0.25f);
        for (int i = 0; i < 4; i++) {
            double x = (i & 1) == 0 ? -1.2 : 1.1, z = (i & 2) == 0 ? -0.42 : 0.34;
            g.box(wood, 0xFFFFFF, x, 0, z, x + 0.1, 0.14, z + 0.1);
        }
        g.box(c, mix(rgb, 0, 0.12f), -1.25, 0.14, -0.48, 1.25, 0.36, 0.46);
        g.box(c, rgb, -1.02, 0.36, -0.28, -0.01, 0.52, 0.5).box(c, rgb, 0.01, 0.36, -0.28, 1.02, 0.52, 0.5);
        g.box(c, rgb, -1.25, 0.36, -0.5, 1.25, 1.08, -0.28);
        g.box(c, rgb, -0.98, 0.54, -0.28, -0.02, 1.0, -0.17).box(c, rgb, 0.02, 0.54, -0.28, 0.98, 1.0, -0.17);
        g.box(c, rgb, -1.28, 0.36, -0.5, -1.03, 0.74, 0.5).box(c, rgb, 1.03, 0.36, -0.5, 1.28, 0.74, 0.5);
        g.box(b("white_wool"), 0xE9DCC3, 0.62, 0.53, -0.16, 0.98, 0.88, -0.03);
        Prop p = movable("sofa", g, 1.28f, 1.08f, 0.5f, null);
        targets.add(new Target("you", p, null, new float[]{-0.74f, 0.5f, -0.3f, -0.1f, 1.85f, 0.45f}));
    }

    private void table() {
        String wood = b("stripped_spruce_log"), top = b("spruce_planks");
        Geo g = new Geo().step(0.25f);
        g.box(top, 0xFFFFFF, -0.62, 0.36, -0.36, 0.62, 0.43, 0.36);
        g.box(top, 0xC8B8A8, -0.52, 0.12, -0.28, 0.52, 0.16, 0.28);
        for (int i = 0; i < 4; i++) {
            double x = (i & 1) == 0 ? -0.58 : 0.5, z = (i & 2) == 0 ? -0.32 : 0.24;
            g.box(wood, 0xFFFFFF, x, 0, z, x + 0.08, 0.36, z + 0.08);
        }
        // Mug, cookies and a map
        g.box(b("white_concrete"), 0xE8E2D6, 0.28, 0.43, 0.02, 0.40, 0.57, 0.14).box(b("white_concrete"), 0xE8E2D6, 0.40, 0.46, 0.065, 0.45, 0.54, 0.095);
        g.shadow(false).box(b("brown_concrete"), 0xB08060, 0.295, 0.571, 0.035, 0.385, 0.573, 0.125, Geo.UP).shadow(true);
        g.box(b("white_concrete"), 0xDCE6EA, -0.12, 0.43, -0.2, 0.18, 0.45, 0.1);
        double[][] cookies = {{-0.07, -0.15, 0.45}, {0.04, -0.12, 0.45}, {-0.03, -0.03, 0.45}, {0.0, -0.1, 0.475}};
        for (double[] k : cookies) {
            g.box(b("orange_terracotta"), 0xE9B787, k[0], k[2], k[1], k[0] + 0.11, k[2] + 0.025, k[1] + 0.11);
            g.shadow(false);
            g.box(b("brown_concrete"), 0x8A6040, k[0] + 0.02, k[2] + 0.025, k[1] + 0.02, k[0] + 0.045, k[2] + 0.03, k[1] + 0.045);
            g.box(b("brown_concrete"), 0x8A6040, k[0] + 0.065, k[2] + 0.025, k[1] + 0.06, k[0] + 0.09, k[2] + 0.03, k[1] + 0.085).shadow(true);
        }
        g.box(b("white_wool"), 0x39537F, -0.5, 0.43, -0.14, -0.22, 0.48, 0.2).box(b("white_wool"), 0x8E3B32, -0.48, 0.48, -0.1, -0.24, 0.52, 0.18);
        g.shadow(false).box(b("gold_block"), 0xFFFFFF, -0.4, 0.52, -0.02, -0.32, 0.523, 0.1, Geo.UP).box(b("gold_block"), 0xFFFFFF, -0.27, 0.5205, -0.1, -0.255, 0.522, 0.18, Geo.UP);
        Prop p = movable("table", g, 0.62f, 0.55f, 0.36f, null);
        targets.add(new Target("recap", p, null, new float[]{-0.52f, 0.43f, -0.16f, -0.2f, 0.57f, 0.22f}));
    }

    private void vitrine() {
        String wood = b("dark_oak_planks"), in = b("white_wool");
        Geo g = new Geo().step(0.25f);
        double w = 1.05, d = 0.32;
        g.box(wood, 0xFFFFFF, -w, 0, -d, w, 0.5, d);
        for (int i = 0; i < 3; i++) g.box(b("spruce_planks"), 0xE9D9C4, -w + 0.06 + i * 0.67, 0.08, d, -w + 0.68 + i * 0.67, 0.42, d + 0.02).box(b("gold_block"), 0xFFFFFF, -w + 0.34 + i * 0.67, 0.23, d + 0.02, -w + 0.4 + i * 0.67, 0.27, d + 0.045);
        g.box(in, 0x3D4A5C, -w + 0.05, 0.5, -d, w - 0.05, 1.85, -d + 0.04, Geo.SOUTH | Geo.NORTH);
        for (int i = 0; i < 4; i++) {
            double x = (i & 1) == 0 ? -w : w - 0.05, z = (i & 2) == 0 ? -d : d - 0.05;
            g.box(wood, 0xFFFFFF, x, 0.5, z, x + 0.05, 1.85, z + 0.05);
        }
        g.box(wood, 0xFFFFFF, -w - 0.03, 1.85, -d - 0.03, w + 0.03, 1.95, d + 0.03);
        g.shadow(false);
        g.box(b("quartz_block_bottom"), 0xCFE4EE, -w + 0.05, 1.14, -d + 0.04, w - 0.05, 1.165, d - 0.05, Geo.UP | Geo.DOWN | Geo.SOUTH);
        g.box(in, 0x3D4A5C, -w + 0.05, 0.5, -d + 0.04, w - 0.05, 0.515, d - 0.05, Geo.UP);
        g.glow(1).box(b("white_concrete"), 0xFFF0CC, -w + 0.12, 1.825, 0.1, w - 0.12, 1.848, 0.16).glow(0);
        for (int i = 0; i < 8; i++) {
            double x = -0.765 + (i % 4) * 0.51, y = i < 4 ? 1.165 : 0.515;
            g.box(b("gold_block"), 0xFFFFFF, x - 0.1, y, 0.17, x + 0.1, y + 0.05, 0.2);
        }
        g.stretch(true).step(8).box(b("glass"), 0xFFFFFF, -w + 0.05, 0.5, d - 0.02, 0, 1.85, d - 0.015, Geo.SOUTH).box(b("glass"), 0xFFFFFF, 0, 0.5, d - 0.02, w - 0.05, 1.85, d - 0.015, Geo.SOUTH);
        Prop p = movable("vitrine", g, 1.08f, 1.95f, 0.35f, null);
        Trophy[] t = {Trophy.DIAMOND, Trophy.ENCHANT, Trophy.ENDER_EYE, Trophy.TOTEM, Trophy.BEACON, Trophy.DEBRIS, Trophy.TRADE, Trophy.DIET};
        for (int i = 0; i < 8; i++) {
            float x = -0.765f + (i % 4) * 0.51f, y = i < 4 ? 1.165f : 0.515f;
            boolean block = t[i] == Trophy.DEBRIS;
            if (view.has(t[i])) spots.add(new Spot(p, t[i], t[i].icon, x, y + (block ? 0.25f : 0.28f), 0, 0, 0, block ? 0.62f : 0.42f, true));
            targets.add(new Target(t[i].key(), p, t[i], new float[]{x - 0.25f, y, -0.3f, x + 0.25f, y + 0.62f, 0.34f}));
        }
    }

    private void lamp() {
        String dark = b("dark_oak_planks");
        Geo g = new Geo().step(0.25f);
        g.box(dark, 0xFFFFFF, -0.17, 0, -0.17, 0.17, 0.05, 0.17).box(dark, 0xFFFFFF, -0.025, 0.05, -0.025, 0.025, 1.6, 0.025);
        g.shadow(false).glow(0.98f);
        g.box(b("white_wool"), 0xFFDDA6, -0.23, 1.55, -0.23, 0.23, 1.72, 0.23).box(b("white_wool"), 0xFFE8BE, -0.19, 1.72, -0.19, 0.19, 1.9, 0.19);
        movable("lamp", g, 0.23f, 1.9f, 0.23f, null);
    }

    private void plant() {
        Geo g = new Geo().step(0.25f);
        g.box(b("terracotta"), 0xFFFFFF, -0.15, 0, -0.15, 0.15, 0.26, 0.15).box(b("terracotta"), 0xFFE8DC, -0.18, 0.26, -0.18, 0.18, 0.32, 0.18).box(b("dirt"), 0xFFFFFF, -0.14, 0.32, -0.14, 0.14, 0.325, 0.14, Geo.UP);
        g.box(b("stripped_jungle_log"), 0xCDBB9A, -0.025, 0.32, -0.025, 0.025, 0.85, 0.025);
        double[][] leaf = {{0, 0.95, 0, 0.21}, {-0.12, 0.72, 0.08, 0.13}, {0.13, 0.78, 0.04, 0.12}, {0.02, 0.66, -0.12, 0.13}, {0.03, 1.18, 0.02, 0.13}};
        for (double[] l : leaf) g.box(b("azalea_leaves"), 0xE8FFE0, l[0] - l[3], l[1] - l[3] * 0.75, l[2] - l[3], l[0] + l[3], l[1] + l[3] * 0.75, l[2] + l[3]);
        movable("plant", g, 0.2f, 1.3f, 0.2f, null);
    }

    private void aquarium() {
        String dark = b("dark_oak_planks");
        Geo g = new Geo().step(0.25f);
        g.box(dark, 0xFFFFFF, -0.6, 0, -0.25, 0.6, 0.5, 0.25).box(b("spruce_planks"), 0xE9D9C4, -0.54, 0.06, 0.25, -0.02, 0.44, 0.27).box(b("spruce_planks"), 0xE9D9C4, 0.02, 0.06, 0.25, 0.54, 0.44, 0.27);
        g.box(b("sand"), 0xFFFFFF, -0.55, 0.5, -0.21, 0.55, 0.57, 0.21);
        g.shadow(false);
        g.box(dark, 0xFFFFFF, -0.58, 1.08, -0.24, 0.58, 1.13, 0.24);
        g.box(b("brain_coral_block"), 0xFFFFFF, 0.2, 0.57, -0.18, 0.38, 0.7, -0.02).box(b("tube_coral_block"), 0xFFFFFF, 0.3, 0.7, -0.14, 0.38, 0.84, -0.06).box(b("horn_coral_block"), 0xFFFFFF, -0.42, 0.57, -0.16, -0.3, 0.72, -0.04);
        for (int i = 0; i < 3; i++) g.box(b("dried_kelp_side"), 0x86C86A, -0.12 + i * 0.09, 0.57, -0.2 + i * 0.05, -0.09 + i * 0.09, 0.82 + i * 0.07, -0.17 + i * 0.05);
        g.glow(1).box(b("white_concrete"), 0xD8F6FF, -0.5, 1.065, -0.05, 0.5, 1.08, 0.05).glow(0);
        g.box(b("light_blue_concrete"), 0x5B93B8, -0.55, 0.57, -0.23, 0.55, 1.08, -0.22);
        g.translucent(true).glow(1).box(b("water_still"), 0x5FA8F0, -0.56, 0.52, -0.21, 0.56, 1.05, 0.22, Geo.SOUTH | Geo.EAST | Geo.WEST | Geo.UP);
        movable("aquarium", g, 0.6f, 1.13f, 0.27f, Trophy.FISH);
    }

    private void jukebox() {
        Geo g = new Geo().step(0.5f).stretch(true);
        g.box(b("jukebox_side"), 0xFFFFFF, -0.24, 0, -0.24, 0.24, 0.48, 0.24, Geo.ALL & ~Geo.UP).box(b("jukebox_top"), 0xFFFFFF, -0.24, 0.47, -0.24, 0.24, 0.48, 0.24, Geo.UP);
        Prop p = movable("jukebox", g, 0.25f, 0.8f, 0.25f, Trophy.JUKEBOX);
        spots.add(new Spot(p, Trophy.JUKEBOX, Items.MUSIC_DISC_CAT, 0, 0.6f, 0, 0, 0, 0.36f, false));
    }

    private void armor() {
        Geo g = new Geo().step(0.25f);
        g.box(b("smooth_stone"), 0xFFFFFF, -0.34, 0, -0.34, 0.34, 0.07, 0.34);
        String o = b("stripped_oak_log");
        g.box(o, 0xE0C8A0, -0.14, 0.07, -0.05, -0.05, 0.75, 0.05).box(o, 0xE0C8A0, 0.05, 0.07, -0.05, 0.14, 0.75, 0.05).box(o, 0xE0C8A0, -0.3, 1.3, -0.05, 0.3, 1.4, 0.05).box(o, 0xE0C8A0, -0.05, 0.75, -0.05, 0.05, 1.5, 0.05).box(b("dark_oak_planks"), 0x8A7A6A, -0.21, 1.5, -0.2, 0.21, 1.92, 0.2);
        movable("armor", g, 0.45f, 2.2f, 0.36f, Trophy.NETHERITE);
    }

    private void bed() {
        String wood = b("dark_oak_planks"), wool = b("white_wool");
        Style s = pick(SOFAS, view.sofa);
        Geo g = new Geo().step(0.25f);
        g.box(wood, 0xFFFFFF, -0.65, 0, -1.05, 0.65, 0.95, -0.95).box(wood, 0xFFFFFF, -0.65, 0, 0.95, 0.65, 0.5, 1.05);
        g.box(wood, 0xFFFFFF, -0.62, 0.12, -0.95, 0.62, 0.28, 0.95).box(wool, 0xF4EEE2, -0.6, 0.28, -0.95, 0.6, 0.44, 0.95);
        g.box(b(s.sprite), s.rgb, -0.635, 0.24, -0.35, 0.635, 0.49, 0.95).box(wool, 0xF4EEE2, -0.635, 0.3, -0.5, 0.635, 0.5, -0.35);
        g.box(wool, 0xFFFFFF, -0.4, 0.44, -0.9, 0.4, 0.57, -0.58);
        movable("bed", g, 0.66f, 0.95f, 1.05f, Trophy.BED);
    }

    private void cup() {
        String q = b("quartz_block_side"), gold = b(view.hours >= 1000 ? "netherite_block" : view.hours >= 500 ? "diamond_block" : "gold_block");
        Geo g = new Geo().step(0.25f);
        g.box(b("quartz_block_top"), 0xFFFFFF, -0.24, 0, -0.24, 0.24, 0.1, 0.24).box(q, 0xFFFFFF, -0.18, 0.1, -0.18, 0.18, 0.75, 0.18).box(b("quartz_block_top"), 0xFFFFFF, -0.23, 0.75, -0.23, 0.23, 0.83, 0.23);
        g.box(gold, 0xFFFFFF, -0.12, 0.83, -0.12, 0.12, 0.89, 0.12).box(gold, 0xFFFFFF, -0.035, 0.89, -0.035, 0.035, 1.02, 0.035);
        g.box(gold, 0xFFFFFF, -0.1, 1.02, -0.1, 0.1, 1.08, 0.1).box(gold, 0xFFFFFF, -0.15, 1.08, -0.15, 0.15, 1.32, 0.15);
        g.box(gold, 0xFFFFFF, -0.24, 1.26, -0.025, -0.15, 1.3, 0.025).box(gold, 0xFFFFFF, -0.24, 1.12, -0.025, -0.2, 1.26, 0.025).box(gold, 0xFFFFFF, -0.24, 1.1, -0.025, -0.15, 1.14, 0.025);
        g.box(gold, 0xFFFFFF, 0.15, 1.26, -0.025, 0.24, 1.3, 0.025).box(gold, 0xFFFFFF, 0.2, 1.12, -0.025, 0.24, 1.26, 0.025).box(gold, 0xFFFFFF, 0.15, 1.1, -0.025, 0.24, 1.14, 0.025);
        movable("cup", g, 0.25f, 1.35f, 0.25f, Trophy.CUP);
    }

    private void cushion() {
        Geo g = new Geo().step(0.25f);
        int c = 0x3F6A6B;
        g.box(b("white_wool"), 0xE9DCC3, -0.38, 0, -0.42, 0.38, 0.07, 0.42);
        g.box(b("white_wool"), c, -0.48, 0, -0.52, 0.48, 0.16, -0.38).box(b("white_wool"), c, -0.48, 0, 0.38, 0.48, 0.11, 0.52);
        g.box(b("white_wool"), c, -0.48, 0, -0.38, -0.36, 0.16, 0.38).box(b("white_wool"), c, 0.36, 0, -0.38, 0.48, 0.16, 0.38);
        movable("cushion", g, 0.48f, 0.85f, 0.52f, Trophy.PET);
    }
}

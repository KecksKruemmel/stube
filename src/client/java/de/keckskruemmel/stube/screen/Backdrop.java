package de.keckskruemmel.stube.screen;

import com.mojang.realmsclient.RealmsMainScreen;
import de.keckskruemmel.stube.data.Store;
import de.keckskruemmel.stube.mixin.JoinMultiplayerScreenAccessor;
import de.keckskruemmel.stube.mixin.SelectWorldScreenAccessor;
import de.keckskruemmel.stube.render.RoomRenderState;
import de.keckskruemmel.stube.render.RoomRenderer;
import de.keckskruemmel.stube.render.Stage;
import de.keckskruemmel.stube.scene.Prop;
import de.keckskruemmel.stube.scene.Room;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.CreateBuffetWorldScreen;
import net.minecraft.client.gui.screens.CreateFlatWorldScreen;
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.PresetFlatWorldScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.client.gui.screens.worldselection.ExperimentsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Every other menu opens inside the room too: the camera walks to the corner that fits and the controls match. */
public final class Backdrop {
    /** Where the camera stands, where it looks (degrees) and half its field of view (radians). */
    public record Shot(float x, float y, float z, float yaw, float pitch, float half) {
        Shot mix(Shot o, float t) {
            return new Shot(Mth.lerp(t, x, o.x), Mth.lerp(t, y, o.y), Mth.lerp(t, z, o.z), Mth.lerp(t, yaw, o.yaw), Mth.lerp(t, pitch, o.pitch), Mth.lerp(t, half, o.half));
        }
        Matrix4f projection(float aspect) { return new Matrix4f().perspective(half * 2, aspect, 0.1f, 60); }
        Matrix4f view() { return new Matrix4f().rotateX((float) Math.toRadians(pitch)).rotateY((float) Math.toRadians(yaw)).translate(-x, -y, -z); }
    }

    private static final int FLIGHT = 700;
    private static Shot from, now;
    private static String spot = "";
    private static long start, last;
    private static String corner = "home";
    private static float lookX, lookY;

    private Backdrop() {}

    /** Glides to a new spot whenever the name changes and follows the goal once it is there. */
    static Shot fly(String name, Shot goal) {
        long t = Util.getMillis();
        if (now == null || t - last > 1000) {
            now = goal;
            start = 0;
        } else if (!name.equals(spot)) {
            from = now;
            start = t;
        }
        spot = name;
        last = t;
        float u = start == 0 ? 1 : Math.min(1, (t - start) / (float) FLIGHT);
        now = u >= 1 ? goal : from.mix(goal, u * u * (3 - 2 * u));
        return now;
    }

    /** One stop of the tour through the room, with a slow drift so it never stands still. */
    static Shot tour(String corner, float aspect, float time) {
        Shot s = shot(corner, Stage.INSTANCE.room, aspect);
        return fly("tour:" + corner, new Shot(s.x + Mth.sin(time * 0.35f) * 0.1f, s.y + Mth.sin(time * 0.27f) * 0.04f, s.z, s.yaw + Mth.sin(time * 0.3f) * 1.6f, s.pitch, s.half));
    }

    /** True while menus outside of a world belong to the room. */
    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        Store s = Store.get();
        return s.enabled && s.menus && mc.level == null && Stage.INSTANCE.room != null && mc.screen != null && mc.screen.getClass() != TitleScreen.class;
    }

    // ---------------------------------------------------------------- picture

    public static void render(Screen screen, GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        Stage stage = Stage.INSTANCE;
        stage.update();
        int w = screen.width, h = screen.height;
        g.fill(0, 0, w, h, 0xFF0B0806);
        float mx = (float) (mc.mouseHandler.xpos() / Math.max(1, mc.getWindow().getScreenWidth())) * 2 - 1, my = (float) (mc.mouseHandler.ypos() / Math.max(1, mc.getWindow().getScreenHeight())) * 2 - 1;
        long t = Util.getMillis();
        float k = 1 - (float) Math.exp(-Math.min(0.1f, (t - last) / 1000f) * 5);
        lookX += (Mth.clamp(mx, -1, 1) - lookX) * k;
        lookY += (Mth.clamp(my, -1, 1) - lookY) * k;
        String hot = selected(screen, stage);
        corner = corner(screen, corner);
        String name = corner;
        if (hot != null) name = hot;
        Shot s = shot(name, stage.room, w / (float) Math.max(1, h));
        s = fly(name, new Shot(s.x + lookX * 0.12f, s.y - lookY * 0.05f, s.z, s.yaw + lookX * 1.6f, s.pitch + lookY, s.half));
        g.guiRenderState.submitPicturesInPictureState(new RoomRenderState(w, h, s.projection(w / (float) Math.max(1, h)), s.view(), stage, hot, lookX, lookY));
    }

    /** A soft dark column behind the text instead of the dark tiles, so the room stays bright on both sides. */
    public static void shade(GuiGraphics g, int x0, int y0, int x1, int y1) {
        g.fill(x0, y0, x1, y1, 0x300F0A06);
        int mid = (x0 + x1) / 2, solid = 180, soft = 90, step = 6;
        int l = Math.max(x0, mid - solid), r = Math.min(x1, mid + solid);
        g.fill(l, y0, r, y1, 0xA00F0A06);
        for (int d = 0; d < soft; d += step) {
            float u = 1 - (d + step / 2f) / soft;
            int color = (int) (0xA0 * u * u * (3 - 2 * u)) << 24 | 0x0F0A06;
            if (l - d > x0) g.fill(Math.max(x0, l - d - step), y0, l - d, y1, color);
            if (r + d < x1) g.fill(r + d, y0, Math.min(x1, r + d + step), y1, color);
        }
    }

    /** The entry picked in the list also lights up in the room. */
    private static String selected(Screen screen, Stage stage) {
        if (screen instanceof SelectWorldScreen s && ((SelectWorldScreenAccessor) s).stube$list() != null) {
            var pick = ((SelectWorldScreenAccessor) s).stube$list().getSelectedOpt();
            if (pick.isPresent()) for (int i = 0; i < stage.worlds.size(); i++) if (stage.worlds.get(i).summary.getLevelId().equals(pick.get().getLevelSummary().getLevelId())) return "world:" + i;
        }
        if (screen instanceof JoinMultiplayerScreen s && ((JoinMultiplayerScreenAccessor) s).stube$list() != null
            && ((JoinMultiplayerScreenAccessor) s).stube$list().getSelected() instanceof ServerSelectionList.OnlineServerEntry e) {
            for (int i = 0; i < stage.servers.size(); i++) if (stage.servers.get(i).data.ip.equals(e.getServerData().ip) && stage.servers.get(i).data.name.equals(e.getServerData().name)) return "server:" + i;
        }
        return null;
    }

    /** Screens nobody knows, like question boxes, stay where the last one was. */
    private static String corner(Screen s, String before) {
        if (s instanceof CreateWorldScreen || s instanceof CreateFlatWorldScreen || s instanceof PresetFlatWorldScreen || s instanceof CreateBuffetWorldScreen || s instanceof ExperimentsScreen) return "new";
        if (s instanceof SelectWorldScreen || s instanceof EditWorldScreen || s instanceof LevelLoadingScreen) return "shelf";
        if (s instanceof ConnectScreen) return "join";
        if (s instanceof JoinMultiplayerScreen || s instanceof SafetyScreen || s instanceof DirectJoinServerScreen || s instanceof ManageServerScreen || s instanceof DisconnectedScreen || s instanceof RealmsMainScreen) return "door";
        if (s instanceof SkinCustomizationScreen) return "sofa";
        if (s instanceof SoundOptionsScreen) return "jukebox";
        if (s instanceof VideoSettingsScreen) return "window";
        if (s instanceof LanguageSelectScreen || s instanceof CreditsAndAttributionScreen) return "books";
        if (s instanceof PackSelectionScreen) return "vitrine";
        if (s instanceof ControlsScreen) return "table";
        if (s instanceof OptionsScreen) return "fire";
        return before;
    }

    /** The room menu calls this, so the next unknown screen starts from the overview. */
    static void home() { corner = "home"; }

    private static Shot shot(String name, Room room, float aspect) {
        float zoom = Mth.clamp(1.6f / aspect, 1, 1.35f);
        if (name.startsWith("world:") || name.equals("new")) {
            int cells = Room.COLS * Room.ROWS, i = Math.min(name.equals("new") ? Stage.INSTANCE.worlds.size() : Integer.parseInt(name.substring(6)), cells - 1);
            float[] c = RoomRenderer.cell(i);
            // The world stands next to the list, not behind it.
            boolean left = i % Room.COLS < Room.COLS / 2;
            return at(c[0] + (left ? 0.9f : -0.9f), c[1] + 0.75f, 3.7f * zoom, c[0], c[1] + 0.3f, 0.5f, 22, aspect, left ? -1 : 1);
        }
        if (name.startsWith("server:")) name = "door";
        return switch (name) {
            case "shelf" -> at(4.6f, 2.2f, 4.5f * zoom, 4.6f, 1.7f, 0.5f, 23, aspect, 0);
            case "books" -> at(4.4f, 1.75f, 4.0f * zoom, 4.55f, 0.95f, 0.5f, 21, aspect, 0);
            case "door" -> at(2.6f, 1.9f, 4.4f * zoom, 1.13f, 1.4f, 0, 22, aspect, -1);
            case "join" -> at(1.8f, 1.75f, 3.1f * zoom, 1.13f, 1.4f, 0, 22, aspect, 0);
            case "window" -> at(7.45f, 2.0f, 3.4f * zoom, 7.55f, 2.05f, 0, 24, aspect, 1);
            case "fire" -> at(7.2f, 1.8f, 6.0f * zoom, 8.35f, 1.05f, 3.2f, 24, aspect, 1);
            case "sofa", "jukebox", "vitrine", "table" -> prop(room, name, zoom, aspect);
            default -> at(4.5f, 2.62f, 9.35f, 4.5f, 1.22f, 0, 23 * zoom, aspect, 0);
        };
    }

    /** Looks at a piece of furniture wherever it stands now, from the open side of the room. */
    private static Shot prop(Room room, String id, float zoom, float aspect) {
        Prop p = room.byId.get(id);
        if (p == null) return shot("fire", room, aspect);
        float d = (id.equals("vitrine") ? 3.4f : 2.7f) * zoom, height = Math.min(1.25f, p.height * 0.75f);
        int side = p.place.x < 4.5f ? -1 : 1;
        if (id.equals("sofa")) {
            Vector3f you = p.toWorld(-0.42f, 1.2f, 0.1f, new Vector3f());
            return at(Mth.clamp(you.x - side * 0.5f, 1, 8), 1.7f, Math.min(9.2f, you.z + 2.9f * zoom), you.x - side * 0.4f, 1.15f, you.z, 23, aspect, side);
        }
        float x = Mth.clamp(p.place.x - side * (id.equals("vitrine") ? 2.6f : 0.8f), 1, 8), z = Math.min(9.2f, p.place.z + d);
        return at(x, height + 0.65f, z, p.place.x, height, p.place.z, 23, aspect, side);
    }

    /** Side -1 puts the target left of the middle, 1 puts it right. Narrow windows keep it centred. */
    private static Shot at(float x, float y, float z, float tx, float ty, float tz, float half, float aspect, int side) {
        float dx = tx - x, dy = ty - y, dz = tz - z;
        double turn = aspect < 1.3f ? 0 : Math.toDegrees(Math.atan(0.62 * aspect * Math.tan(Math.toRadians(half))));
        return new Shot(x, y, z, (float) (Math.toDegrees(Math.atan2(dx, -dz)) - side * turn), (float) Math.toDegrees(Math.atan2(-dy, Math.sqrt(dx * dx + dz * dz))), (float) Math.toRadians(half));
    }

    // ---------------------------------------------------------------- controls

    private static final int IDLE = 0xF0332317, HOT = 0xF05E3F26, LINE = 0x50FFD98A;

    /** Draws a vanilla control in the style of the room. False leaves it to the game. */
    public static boolean sprite(GuiGraphics g, Identifier id, int x, int y, int w, int h) {
        if (!id.getNamespace().equals("minecraft") || !id.getPath().startsWith("widget/") || !active()) return false;
        int x1 = x + w, y1 = y + h;
        switch (id.getPath().substring(7)) {
            case "button", "slider" -> {
                SmallButton.panel(g, x, y, x1, y1, IDLE);
                g.fill(x + 1, y, x1 - 1, y + 1, 0x30FFE3B8);
            }
            case "button_disabled" -> SmallButton.panel(g, x, y, x1, y1, 0xB0221811);
            case "button_highlighted" -> {
                SmallButton.panel(g, x, y, x1, y1, HOT);
                g.fill(x + 1, y1 - 1, x1 - 1, y1, SmallButton.GOLD);
            }
            case "slider_highlighted" -> SmallButton.panel(g, x, y, x1, y1, HOT);
            case "slider_handle" -> SmallButton.panel(g, x + 2, y + 1, x1 - 2, y1 - 1, 0xFF8A6A45);
            case "slider_handle_highlighted" -> SmallButton.panel(g, x + 2, y + 1, x1 - 2, y1 - 1, 0xFFB08850);
            case "text_field", "text_field_highlighted" -> {
                boolean on = id.getPath().endsWith("highlighted");
                SmallButton.panel(g, x, y, x1, y1, on ? SmallButton.GOLD : 0xFF6B5136);
                g.fill(x + 1, y + 1, x1 - 1, y1 - 1, 0xFF150E09);
            }
            case "tab", "tab_highlighted" -> SmallButton.panel(g, x + 1, y + 3, x1 - 1, y1, id.getPath().endsWith("highlighted") ? HOT : 0xA01B130D);
            case "tab_selected", "tab_selected_highlighted" -> SmallButton.panel(g, x + 1, y, x1 - 1, y1 + 1, HOT);
            case "scroller_background" -> g.fill(x + 2, y, x1 - 1, y1, 0x601B130D);
            case "scroller" -> SmallButton.panel(g, x + 1, y, x1, y1, 0xFFC9A263);
            case "checkbox", "checkbox_highlighted", "checkbox_selected", "checkbox_selected_highlighted" -> {
                SmallButton.panel(g, x, y, x1, y1, id.getPath().endsWith("highlighted") ? SmallButton.GOLD : 0xFF8A6A45);
                g.fill(x + 1, y + 1, x1 - 1, y1 - 1, 0xFF150E09);
                if (id.getPath().contains("selected")) SmallButton.panel(g, x + 4, y + 4, x1 - 4, y1 - 4, SmallButton.GOLD);
            }
            default -> { return false; }
        }
        return true;
    }

    /** The tiled backgrounds and the lines between header, list and footer. */
    public static boolean texture(GuiGraphics g, Identifier id, int x0, int y0, int x1, int y1) {
        if (!id.getNamespace().equals("minecraft") || !id.getPath().startsWith("textures/gui/") || !active()) return false;
        switch (id.getPath().substring(13)) {
            case "menu_background.png" -> { if (y1 - y0 > 40) shade(g, x0, y0, x1, y1); }
            case "menu_list_background.png" -> g.fill(x0, y0, x1, y1, 0x28100A06);
            case "tab_header_background.png" -> g.fill(x0, y0, x1, y1, 0xA00F0A06);
            case "header_separator.png", "footer_separator.png" -> g.fill(x0, y0 + 1, x1, y1, LINE);
            default -> { return false; }
        }
        return true;
    }

    public static void selection(GuiGraphics g, int x0, int y0, int x1, int y1, boolean focused) {
        SmallButton.panel(g, x0, y0, x1, y1, focused ? SmallButton.GOLD : 0xFF8A6A45);
        g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, 0xF0342215);
    }
}

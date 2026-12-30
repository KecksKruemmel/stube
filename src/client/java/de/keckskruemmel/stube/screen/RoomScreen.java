package de.keckskruemmel.stube.screen;

import com.mojang.blaze3d.platform.InputConstants;
import de.keckskruemmel.stube.StubeClient;
import de.keckskruemmel.stube.data.Music;
import de.keckskruemmel.stube.data.Pictures;
import de.keckskruemmel.stube.data.Recap;
import de.keckskruemmel.stube.data.RoomCode;
import de.keckskruemmel.stube.data.ServerWatch;
import de.keckskruemmel.stube.data.Store;
import de.keckskruemmel.stube.data.Trophy;
import de.keckskruemmel.stube.data.TrophyTracker;
import de.keckskruemmel.stube.render.RoomRenderState;
import de.keckskruemmel.stube.render.RoomRenderer;
import de.keckskruemmel.stube.render.Stage;
import de.keckskruemmel.stube.scene.Prop;
import de.keckskruemmel.stube.scene.Room;
import de.keckskruemmel.stube.scene.RoomView;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.animal.wolf.WolfSoundVariants;
import com.mojang.realmsclient.RealmsMainScreen;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelSummary;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.text.DateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The main menu. Extends the title screen, so other mods still recognise it as one. */
public final class RoomScreen extends TitleScreen {
    private enum Mode { MENU, DECORATE, TROPHIES, PHOTO, REPLAY, RECAP, PICTURE }

    private static final Component COPYRIGHT = Component.translatable("title.credits");
    private final Stage stage = Stage.INSTANCE;
    private Mode mode = Mode.MENU;
    private Room.Target hover;
    private Prop dragging;
    private float grabX, grabY, grabZ;
    private Room.Target pressed;
    private double pressX, pressY, scrolled;
    /** Flight into a world model before it loads. */
    private Room.Target dive;
    private long diveStart;
    private record Look(Map<String, Store.Place> furniture, int wall, int floor, int sofa) {}
    private static final ArrayDeque<Look> UNDO = new ArrayDeque<>();
    private List<Trophy> timeline = List.of();
    private int timelineAt;
    private long timelineNext;
    private float slow;
    private int slowFrames;
    private float zoom, zoomGoal, lookX, lookY;
    private long lastFrame;
    private boolean photoDrawn;
    private Matrix4f projection = new Matrix4f(), view = new Matrix4f();
    private String notice = "";
    private long noticeUntil;
    private boolean loaded;
    private static boolean vanillaInit;
    private RecapShow recap;
    private boolean recapPhoto;
    private int picture;

    public RoomScreen() { super(false); }

    /** For the automated test. */
    public static boolean HOLD_RECAP;
    public String modeName() { return mode.name(); }
    public int recapPage() { return recap == null ? -1 : recap.page(); }

    // ---------------------------------------------------------------- widgets

    @Override
    protected void init() {
        if (!loaded) {
            loaded = true;
            stage.replay = Long.MAX_VALUE;
            stage.refresh();
            stage.markDirty();
            if (!vanillaInit) {
                vanillaInit = true;
                // Iris prepares its shader pack from the vanilla title screen.
                if (FabricLoader.getInstance().isModLoaded("iris")) super.init();
            }
        }
        build();
    }

    private void build() {
        clearWidgets();
        if (mode == Mode.PHOTO || mode == Mode.TROPHIES || mode == Mode.REPLAY || recapPhoto) return;
        List<AbstractWidget> row = new ArrayList<>();
        if (mode == Mode.RECAP) {
            if (recap.last()) {
                row.add(button(Component.translatable("stube.recap.save"), b -> { recapPhoto = true; photoDrawn = false; rebuild(); }));
                row.add(button(Component.translatable("stube.recap.again"), b -> startRecap()));
                row.add(button(Component.translatable("gui.done"), b -> leaveShow()));
                rows = 1;
                layout(row, height - 26);
            }
            return;
        }
        if (mode == Mode.PICTURE) {
            AbstractWidget back = button(Component.literal("<"), b -> Pictures.step(picture, -1)), next = button(Component.literal(">"), b -> Pictures.step(picture, 1));
            back.active = next.active = Pictures.files.size() > 1;
            row.add(back);
            row.add(button(Component.translatable("gui.done"), b -> leaveShow()));
            row.add(next);
            rows = 1;
            layout(row, height - 26);
            return;
        }
        if (mode == Mode.DECORATE) {
            Store s = Store.get();
            row.add(button(choice("stube.wall", "stube.wall." + Room.WALLS[Math.floorMod(s.wall, Room.WALLS.length)].id()), b -> style(() -> s.wall = next(s.wall, Room.WALLS.length))));
            row.add(button(choice("stube.floor", "stube.floor." + Room.FLOORS[Math.floorMod(s.floor, Room.FLOORS.length)].id()), b -> style(() -> s.floor = next(s.floor, Room.FLOORS.length))));
            row.add(button(choice("stube.fabric", "color.minecraft." + color(s.sofa)), b -> style(() -> s.sofa = next(s.sofa, Room.SOFAS.length))));
            row.add(button(choice("stube.light", "stube.light." + Math.floorMod(s.light, 4)), b -> style(() -> s.light = next(s.light, 4))));
            row.add(button(choice("stube.shader", "stube.shader." + Mth.clamp(s.shader, 0, 2)), b -> { s.shader = (Math.floorMod(s.shader, 3) + 2) % 3; s.autoQuality = false; RoomRenderer.chosen(); s.save(); rebuild(); }));
            row.add(button(choice("stube.menus", s.menus ? "options.on" : "options.off"), b -> { s.menus = !s.menus; s.save(); rebuild(); }));
            row.add(button(Component.translatable("stube.reset"), b -> style(() -> s.furniture.clear())));
            AbstractWidget undo = button(Component.translatable("stube.undo"), b -> undo());
            undo.active = !UNDO.isEmpty();
            row.add(undo);
            row.add(button(Component.translatable("gui.done"), b -> { mode = Mode.MENU; rebuild(); }));
        } else if (stage.visit != null) {
            row.add(button(Component.translatable("stube.photo"), b -> photo()));
            row.add(button(Component.translatable("stube.home"), b -> { stage.visit = null; stage.markDirty(); rebuild(); }));
        } else {
            row.add(button(Component.translatable("menu.singleplayer"), b -> minecraft.setScreen(new SelectWorldScreen(this))));
            AbstractWidget multi = button(Component.translatable("menu.multiplayer"), b -> multiplayer());
            multi.active = minecraft.allowsMultiplayer();
            row.add(multi);
            row.add(button(Component.translatable("menu.options"), b -> minecraft.setScreen(new OptionsScreen(this, minecraft.options))));
            if (FabricLoader.getInstance().isModLoaded("modmenu")) row.add(button(Component.translatable("stube.mods"), b -> openModMenu()));
            row.add(button(Component.translatable("stube.decorate"), b -> { mode = Mode.DECORATE; zoomGoal = 0; rebuild(); }));
            row.add(button(Component.translatable("menu.quit"), b -> minecraft.stop()));

            List<AbstractWidget> side = new ArrayList<>(List.of(
                button(Component.translatable("stube.photo"), b -> photo()),
                button(Component.translatable("stube.recap"), b -> startRecap()),
                button(Component.translatable("stube.replay"), b -> replay()),
                button(Component.translatable(Music.on() ? "stube.music.on" : "stube.music.off"), b -> music()),
                button(Component.translatable("stube.share"), b -> share()),
                button(Component.translatable("stube.visit"), b -> visit()),
                button(Component.translatable("menu.online"), b -> minecraft.setScreen(new RealmsMainScreen(this)))));
            side.get(6).active = minecraft.allowsMultiplayer();
            if (FabricLoader.getInstance().isModLoaded("iris")) side.add(button(Component.translatable("stube.packs"), b -> openIris()));
            side.add(button(Component.translatable("stube.classic"), b -> classic()));
            int y = 8, sw = 72, gapY = Math.min(19, Math.max(17, (height - 60) / side.size()));
            for (AbstractWidget w : side) sw = Math.max(sw, font.width(w.getMessage()) + 12);
            for (AbstractWidget w : side) {
                w.setWidth(sw);
                w.setHeight(16);
                w.setPosition(width - sw - 8, y);
                y += gapY;
                addRenderableWidget(w);
            }
        }
        int need = 0;
        for (AbstractWidget w : row) need += font.width(w.getMessage()) + 14;
        rows = need > width - 16 ? 2 : 1;
        int first = rows == 2 ? (row.size() + 1) / 2 : row.size();
        layout(row.subList(0, first), height - 34 - (rows - 1) * 22);
        if (rows == 2) layout(row.subList(first, row.size()), height - 34);
    }

    private int rows = 1;

    private void layout(List<AbstractWidget> row, int y) {
        int gap = 4, max = (width - 16 - gap * (row.size() - 1)) / row.size(), total = -gap;
        for (AbstractWidget w : row) {
            w.setWidth(Mth.clamp(font.width(w.getMessage()) + 18, Math.min(64, max), max));
            total += w.getWidth() + gap;
        }
        int x = (width - total) / 2;
        for (AbstractWidget w : row) {
            w.setPosition(x, y);
            x += w.getWidth() + gap;
            addRenderableWidget(w);
        }
    }

    /** Goes through the full init, so buttons of other mods come back too. */
    private void rebuild() { init(width, height); }

    private static int next(int v, int n) { return (Math.floorMod(v, n) + 1) % n; }

    private static String color(int sofa) {
        String id = Room.SOFAS[Math.floorMod(sofa, Room.SOFAS.length)].id();
        return id.equals("gray") ? "light_gray" : id.equals("black") ? "gray" : id;
    }

    private static Component choice(String label, String value) {
        return Component.translatable(label).append(": ").append(Component.translatable(value));
    }

    private SmallButton button(Component text, java.util.function.Consumer<SmallButton> action) { return new SmallButton(0, 0, 80, 20, text, action); }

    private void remember() {
        Store s = Store.get();
        Map<String, Store.Place> copy = new LinkedHashMap<>();
        s.furniture.forEach((k, v) -> copy.put(k, v.copy()));
        UNDO.push(new Look(copy, s.wall, s.floor, s.sofa));
        if (UNDO.size() > 30) UNDO.removeLast();
    }

    private void undo() {
        if (UNDO.isEmpty()) return;
        Look l = UNDO.pop();
        Store s = Store.get();
        s.furniture.clear();
        l.furniture.forEach(s::put);
        s.wall = l.wall; s.floor = l.floor; s.sofa = l.sofa;
        s.save();
        stage.markDirty();
        rebuild();
    }

    private void style(Runnable change) {
        remember();
        change.run();
        Store.get().save();
        stage.markDirty();
        rebuild();
    }

    private void say(Component text) {
        notice = text.getString();
        noticeUntil = Util.getMillis() + 3500;
    }

    // ---------------------------------------------------------------- actions

    private void multiplayer() {
        minecraft.setScreen(minecraft.options.skipMultiplayerWarning ? new JoinMultiplayerScreen(this) : new SafetyScreen(this));
    }

    private void openModMenu() {
        try {
            Object screen = Class.forName("com.terraformersmc.modmenu.api.ModMenuApi").getMethod("createModsScreen", Screen.class).invoke(null, this);
            minecraft.setScreen((Screen) screen);
        } catch (ReflectiveOperationException e) {
            StubeClient.LOG.warn("Could not open Mod Menu", e);
        }
    }

    private void openIris() {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            minecraft.setScreen((Screen) api.getMethod("openMainIrisScreenObj", Object.class).invoke(api.getMethod("getInstance").invoke(null), this));
        } catch (ReflectiveOperationException e) {
            StubeClient.LOG.warn("Could not open the Iris screen", e);
        }
    }

    /** Empties the room and lets every trophy come back in the order it was earned. */
    private void replay() {
        Store s = Store.get();
        timeline = java.util.Arrays.stream(Trophy.values()).filter(t -> s.unlock(t) != null).sorted(Comparator.comparingLong(t -> s.unlock(t).time)).toList();
        if (timeline.isEmpty()) {
            say(Component.translatable("stube.replay.empty"));
            return;
        }
        timelineAt = -1;
        timelineNext = 0;
        stage.replay = -1;
        stage.markDirty();
        mode = Mode.REPLAY;
        zoomGoal = 0;
        rebuild();
    }

    private void stepReplay() {
        long now = Util.getMillis();
        if (!stage.idle() || stage.room == null) return;
        if (timelineNext == 0) timelineNext = now + 900;
        if (now < timelineNext) return;
        if (timelineAt + 1 >= timeline.size()) {
            endReplay();
            return;
        }
        // Trophies with the same date arrive together.
        stage.replay = Store.get().unlock(timeline.get(++timelineAt)).time;
        while (timelineAt + 1 < timeline.size() && Store.get().unlock(timeline.get(timelineAt + 1)).time <= stage.replay) timelineAt++;
        stage.markDirty();
        timelineNext = now + (timelineAt + 1 == timeline.size() ? 3500 : 650);
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f + 0.6f * timelineAt / timeline.size()));
    }

    private void endReplay() {
        stage.replay = Long.MAX_VALUE;
        stage.markDirty();
        mode = Mode.MENU;
        rebuild();
    }

    private void startRecap() {
        if (Recap.current.empty()) {
            say(Component.translatable("stube.recap.empty"));
            return;
        }
        recap = new RecapShow(locale());
        mode = Mode.RECAP;
        zoomGoal = zoom = 0;
        rebuild();
    }

    private void turnPage(int by) {
        if (!recap.step(by)) return;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1, 0.8f));
        rebuild();
    }

    private void leaveShow() {
        mode = Mode.MENU;
        recap = null;
        recapPhoto = false;
        rebuild();
    }

    /** First click starts the music, the next one stops it. */
    private void music() {
        if (Music.on()) {
            Music.stop();
            say(Component.translatable("stube.music.stopped"));
        } else {
            Music.next();
            say(Component.translatable("stube.music.now", Music.title()));
        }
        rebuild();
    }

    private void classic() {
        Store.get().enabled = false;
        Store.get().save();
        minecraft.setScreen(new TitleScreen());
    }

    private void photo() {
        mode = Mode.PHOTO;
        photoDrawn = false;
        zoomGoal = zoom = 0;
        rebuild();
    }

    private void share() {
        minecraft.keyboardHandler.setClipboard(RoomCode.encode(RoomView.export()));
        say(Component.translatable("stube.shared"));
    }

    private void visit() {
        RoomCode code = RoomCode.decode(minecraft.keyboardHandler.getClipboard());
        if (code == null) {
            say(Component.translatable("stube.visit.empty"));
            return;
        }
        stage.visit = RoomView.of(code);
        stage.markDirty();
        rebuild();
    }

    /** Pointing at a new trophy once is enough to remove its tag. */
    private void markSeen(Room.Target t) {
        Store.Unlock u = t.trophy() == null || stage.visit != null ? null : Store.get().unlock(t.trophy());
        if (u == null || u.seen) return;
        u.seen = true;
        Store.get().save();
    }

    private void click(Room.Target t) {
        if (stage.visit != null) return;
        String id = t.id();
        if (id.equals("you")) {
            stage.waving = Util.getMillis() + 1600;
        } else if (id.equals("recap")) {
            startRecap();
        } else if (id.equals("jukebox")) {
            music();
        } else if (id.startsWith("picture:")) {
            int i = Integer.parseInt(id.substring(8));
            if (Pictures.FRAMES[i].texture == null) return;
            picture = i;
            mode = Mode.PICTURE;
            rebuild();
        } else if (id.equals("cushion")) {
            stage.petted = Util.getMillis() + 1800;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WOLF_SOUNDS.get(WolfSoundVariants.SoundSet.CLASSIC).ambientSound(), 1));
        } else if (id.startsWith("world:")) {
            int i = Integer.parseInt(id.substring(6));
            if (i < stage.worlds.size()) {
                LevelSummary s = stage.worlds.get(i).summary;
                if (s.primaryActionActive() && minecraft.getLevelSource().levelExists(s.getLevelId())) minecraft.createWorldOpenFlows().openWorld(s.getLevelId(), () -> minecraft.setScreen(new RoomScreen()));
                else minecraft.setScreen(new SelectWorldScreen(this));
            } else if (i == stage.worlds.size() && stage.worldsLoaded) {
                if (stage.worldCount > i) minecraft.setScreen(new SelectWorldScreen(this));
                else CreateWorldScreen.openFresh(minecraft, () -> minecraft.setScreen(this));
            }
        } else if (id.equals("books")) {
            minecraft.setScreen(new SelectWorldScreen(this));
        } else if (id.startsWith("server:") || id.equals("door")) {
            if (!minecraft.allowsMultiplayer()) return;
            int i = id.equals("door") ? 99 : Integer.parseInt(id.substring(7));
            if (i < stage.servers.size() && minecraft.options.skipMultiplayerWarning) {
                ServerData d = stage.servers.get(i).data;
                ConnectScreen.startConnecting(this, minecraft, ServerAddress.parseString(d.ip), d, false, null);
            } else multiplayer();
        }
    }

    // ---------------------------------------------------------------- camera and picking

    private void camera(int mx, int my) {
        long now = Util.getMillis();
        float dt = lastFrame == 0 ? 1 : Math.min(0.1f, (now - lastFrame) / 1000f), k = lastFrame == 0 ? 1 : 1 - (float) Math.exp(-dt * 7);
        lastFrame = now;
        float gx = mode == Mode.PHOTO ? 0 : Mth.clamp(mx / (float) width * 2 - 1, -1, 1), gy = mode == Mode.PHOTO ? 0 : Mth.clamp(my / (float) height * 2 - 1, -1, 1);
        lookX += (gx - lookX) * k;
        lookY += (gy - lookY) * k;
        zoom += (zoomGoal - zoom) * k;
        float aspect = width / (float) Math.max(1, height);
        // Narrow windows get a wider lens, so both side walls stay visible.
        double half = Math.max(Math.toRadians(46) / 2, Math.atan(Math.tan(Math.toRadians(36.5)) / aspect));
        half = Mth.lerp(zoom, half, Math.toRadians(8.5));
        float yaw = lookX * (3.5f + 23 * zoom), pitch = 8.5f + lookY * (2 + 13 * zoom);
        float ex = 4.5f + lookX * 0.45f, ey = 2.62f - lookY * 0.12f, ez = 9.35f;
        if (dive != null) {
            float u = Mth.clamp((now - diveStart) / (float) DIVE, 0, 1);
            u = u * u * (3 - 2 * u);
            float[] b = dive.box();
            half = Mth.lerp(u, half, Math.toRadians(16));
            yaw *= 1 - u;
            pitch = Mth.lerp(u, pitch, 12);
            ex = Mth.lerp(u, ex, (b[0] + b[3]) / 2);
            ey = Mth.lerp(u, ey, b[1] + 0.52f);
            ez = Mth.lerp(u, ez, 1.45f);
        }
        // Coming back from another menu, the camera walks home first.
        Backdrop.home();
        Backdrop.Shot goal = new Backdrop.Shot(ex, ey, ez, yaw, pitch, (float) half);
        Backdrop.Shot shot = mode == Mode.RECAP && stage.room != null ? goal : Backdrop.fly("home", goal);
        if (mode == Mode.RECAP && stage.room != null) shot = Backdrop.tour(recap.corner(), aspect, (now % 600_000) / 1000f);
        projection = shot.projection(aspect);
        view = shot.view();
    }

    private static final int DIVE = 750;

    private Vector3f[] ray(double mx, double my) {
        Matrix4f inv = new Matrix4f(projection).mul(view).invert();
        float x = (float) (mx / width * 2 - 1), y = (float) (1 - my / height * 2);
        Vector4f a = inv.transform(new Vector4f(x, y, 0.1f, 1)), b = inv.transform(new Vector4f(x, y, 0.95f, 1));
        Vector3f o = new Vector3f(a.x / a.w, a.y / a.w, a.z / a.w), d = new Vector3f(b.x / b.w, b.y / b.w, b.z / b.w).sub(o).normalize();
        return new Vector3f[]{o, d};
    }

    private Room.Target pick(double mx, double my, boolean furnitureOnly) {
        if (stage.room == null) return null;
        Vector3f[] r = ray(mx, my);
        Room.Target best = null;
        float bestT = Float.POSITIVE_INFINITY;
        for (Room.Target t : stage.room.targets) {
            boolean furniture = t.prop().movable && t.id().equals(t.prop().id);
            if (furnitureOnly && !furniture) continue;
            float[] b = t.box();
            float d = Prop.hit(t.prop().toLocal(r[0], new Vector3f()), t.prop().dirToLocal(r[1], new Vector3f()), b[0], b[1], b[2], b[3], b[4], b[5]);
            if (furniture && !furnitureOnly) d += t.id().equals("rug") ? 3 : 0.5f;
            if (furnitureOnly && t.id().equals("rug")) d += 3;
            if (d < bestT) { bestT = d; best = t; }
        }
        return best;
    }

    /** Where the mouse ray crosses the given height, so tall pieces follow the cursor exactly. */
    private float[] pointAt(double mx, double my, float y) {
        Vector3f[] r = ray(mx, my);
        float t = (y - r[0].y) / r[1].y;
        if (!(t > 0 && t < 30)) return null;
        return new float[]{r[0].x + r[1].x * t, r[0].z + r[1].z * t};
    }

    // ---------------------------------------------------------------- input

    private boolean overWidget(double mx, double my) {
        return children().stream().anyMatch(c -> c.isMouseOver(mx, my));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (dive != null) {
            dive = null;
            return true;
        }
        if (mode == Mode.TROPHIES) {
            mode = Mode.MENU;
            rebuild();
            return true;
        }
        if (mode == Mode.REPLAY) {
            endReplay();
            return true;
        }
        for (var c : new ArrayList<>(children())) if (c.mouseClicked(e, twice)) { setFocused(c); return true; }
        if (mode == Mode.RECAP) {
            if (!recapPhoto && !recap.last()) turnPage(e.button() == 1 || e.x() < width * 0.25 ? -1 : 1);
            return true;
        }
        if (mode == Mode.PICTURE) {
            leaveShow();
            return true;
        }
        if (e.button() != 0 || mode == Mode.PHOTO) return false;
        if (mode == Mode.MENU) {
            if (onPlate(e.x(), e.y())) {
                mode = Mode.TROPHIES;
                rebuild();
                return true;
            }
            if (e.y() > height - 11 && e.x() > width - font.width(COPYRIGHT) - 2) {
                minecraft.setScreen(new CreditsAndAttributionScreen(this));
                return true;
            }
            // Acts on release, so sliding away cancels.
            pressed = pick(e.x(), e.y(), false);
            pressX = e.x();
            pressY = e.y();
            return pressed != null;
        }
        if (stage.room == null || stage.room.view.visiting != null) return false;
        Room.Target t = pick(e.x(), e.y(), true);
        if (t == null) return false;
        Vector3f[] r = ray(e.x(), e.y());
        float[] b = t.box();
        float d = Prop.hit(t.prop().toLocal(r[0], new Vector3f()), t.prop().dirToLocal(r[1], new Vector3f()), b[0], b[1], b[2], b[3], b[4], b[5]);
        grabY = Math.min(1.7f, r[0].y + r[1].y * d);
        float[] f = pointAt(e.x(), e.y(), grabY);
        if (f == null) return false;
        remember();
        dragging = t.prop();
        grabX = dragging.place.x - f[0];
        grabZ = dragging.place.z - f[1];
        return true;
    }

    /** The room may have been rebuilt since the piece was grabbed. */
    private void followRoom() {
        if (dragging == null || stage.room == null) return;
        Prop live = stage.room.byId.get(dragging.id);
        if (live == null) dragging = null;
        else if (live != dragging) {
            live.place.set(dragging.place);
            dragging = live;
        }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        followRoom();
        if (dragging == null) return super.mouseDragged(e, dx, dy);
        float[] f = pointAt(e.x(), e.y(), grabY);
        if (f != null) place(dragging, f[0] + grabX, f[1] + grabZ);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        followRoom();
        if (dragging != null) {
            Prop p = dragging;
            dragging = null;
            persist(p);
            rebuild();
            return true;
        }
        Room.Target t = pressed;
        pressed = null;
        if (t != null && mode == Mode.MENU) {
            Room.Target now = pick(e.x(), e.y(), false);
            if (now != null && now.id().equals(t.id()) && Math.hypot(e.x() - pressX, e.y() - pressY) < 5) {
                if (t.id().startsWith("world:") && stage.visit == null && Integer.parseInt(t.id().substring(6)) < stage.worlds.size()) {
                    dive = t;
                    diveStart = Util.getMillis();
                } else click(t);
            }
            return true;
        }
        return super.mouseReleased(e);
    }

    /** Snaps to a small grid and keeps the piece clear of everything built in. */
    private static void place(Prop p, float x, float z) {
        p.place.x = Math.round(x * 16) / 16f;
        p.place.z = Math.round(z * 16) / 16f;
        Room.fit(p);
    }

    private void rotate(Prop p, int steps) {
        if (stage.room == null || stage.room.view.visiting != null) return;
        if (dragging == null) remember();
        p.place.yaw = Mth.wrapDegrees(Math.round(p.place.yaw / 15f) * 15 + steps * 15);
        place(p, p.place.x, p.place.z);
        if (dragging == null) persist(p);
    }

    private void persist(Prop p) {
        if (stage.room == null || stage.room.view.visiting != null) return;
        Store.get().put(p.id, p.place.copy());
        Store.get().save();
        stage.markDirty();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double h, double v) {
        if (mode == Mode.DECORATE) {
            Prop p = dragging != null ? dragging : hover == null ? null : hover.prop();
            scrolled += v;
            int steps = (int) scrolled;
            scrolled -= steps;
            if (steps != 0 && p != null && p.movable) rotate(p, steps);
            return true;
        }
        if (mode == Mode.MENU) zoomGoal = Mth.clamp(zoomGoal + (float) v * 0.2f, 0, 1);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (dive != null) {
            dive = null;
            return true;
        }
        if (mode == Mode.RECAP && !recapPhoto) {
            if (e.key() == InputConstants.KEY_RIGHT || !recap.last() && (e.key() == InputConstants.KEY_SPACE || e.key() == InputConstants.KEY_RETURN)) { turnPage(1); return true; }
            if (e.key() == InputConstants.KEY_LEFT) { turnPage(-1); return true; }
        }
        if (mode == Mode.PICTURE && (e.key() == InputConstants.KEY_RIGHT || e.key() == InputConstants.KEY_LEFT)) {
            Pictures.step(picture, e.key() == InputConstants.KEY_RIGHT ? 1 : -1);
            return true;
        }
        if (e.key() == InputConstants.KEY_ESCAPE && (mode == Mode.RECAP || mode == Mode.PICTURE)) {
            leaveShow();
            return true;
        }
        if (e.key() == InputConstants.KEY_ESCAPE && mode == Mode.REPLAY) {
            endReplay();
            return true;
        }
        if (e.key() == InputConstants.KEY_ESCAPE && mode == Mode.MENU && stage.visit != null) {
            stage.visit = null;
            stage.markDirty();
            rebuild();
            return true;
        }
        if (mode == Mode.DECORATE && e.key() == InputConstants.KEY_Z && e.hasControlDown()) {
            undo();
            return true;
        }
        if (e.key() == InputConstants.KEY_ESCAPE && mode != Mode.MENU) {
            mode = Mode.MENU;
            rebuild();
            return true;
        }
        if (e.key() == InputConstants.KEY_ESCAPE && zoomGoal > 0) {
            zoomGoal = 0;
            return true;
        }
        if (mode == Mode.DECORATE && e.key() == InputConstants.KEY_R) {
            Prop p = dragging != null ? dragging : hover == null ? null : hover.prop();
            if (p != null && p.movable) rotate(p, 1);
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    public void tick() {
        if (stage.visit == null) stage.watchServers();
        if (mode == Mode.RECAP && !recapPhoto && !HOLD_RECAP && recap.tick()) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1, 0.8f));
            rebuild();
        }
        if (recapPhoto && photoDrawn) {
            Screenshot.grab(minecraft.gameDirectory, minecraft.getMainRenderTarget(), msg -> minecraft.execute(() -> say(msg)));
            leaveShow();
        }
        if (mode == Mode.REPLAY) stepReplay();
        if (dive != null && Util.getMillis() - diveStart > DIVE + 60) {
            Room.Target t = dive;
            dive = null;
            // Not inside the tick: opening a world replaces this screen.
            minecraft.schedule(() -> click(t));
            return;
        }
        // The frame drawn last is still in the main target at this point.
        if (mode == Mode.PHOTO && photoDrawn) {
            Screenshot.grab(minecraft.gameDirectory, minecraft.getMainRenderTarget(), msg -> minecraft.execute(() -> say(msg)));
            mode = Mode.MENU;
            rebuild();
        }
    }

    @Override public void removed() { ServerWatch.quiet(); }
    @Override public void added() { loaded = false; dive = null; }

    // ---------------------------------------------------------------- drawing

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0xFF0B0806);
        long before = lastFrame;
        camera(mx, my);
        stage.update();
        followRoom();
        watchSpeed(lastFrame - before);
        boolean free = mode != Mode.PHOTO && mode != Mode.TROPHIES && mode != Mode.REPLAY && mode != Mode.RECAP && mode != Mode.PICTURE && dive == null && !overWidget(mx, my);
        hover = dragging != null || !free ? null : pick(mx, my, mode == Mode.DECORATE);
        String hot = dragging != null ? dragging.id : hover == null ? null : hover.id();
        if (mode == Mode.MENU && hover != null && hover.prop().movable && hover.id().equals(hover.prop().id) && hover.trophy() == null) hot = null;
        if (stage.room != null) g.guiRenderState.submitPicturesInPictureState(new RoomRenderState(width, height, projection, view, stage, hot, lookX, lookY));
        float fade = stage.fade();
        g.nextStratum();
        if (fade < 1) g.fill(0, 0, width, height, (int) ((1 - fade) * 255) << 24 | 0x0B0806);
        if (dive != null) {
            float u = (Util.getMillis() - diveStart - DIVE * 0.72f) / (DIVE * 0.28f);
            if (u > 0) g.fill(0, 0, width, height, (int) (Math.min(1, u) * 255) << 24);
            return;
        }
        if (mode == Mode.REPLAY) {
            caption(g);
            return;
        }
        if (mode == Mode.RECAP) {
            recap.render(g, font, width, height, recapPhoto);
            for (var c : children()) if (c instanceof Renderable w) w.render(g, mx, my, delta);
            if (recapPhoto) photoDrawn = true;
            return;
        }
        if (mode == Mode.PICTURE) {
            showPicture(g);
            for (var c : children()) if (c instanceof Renderable w) w.render(g, mx, my, delta);
            return;
        }
        if (mode == Mode.PHOTO) {
            if (stage.room != null) {
                Component name = plateName(), stats = plateStats(stage.room.view);
                g.drawString(font, name, 10, height - 26, 0xE0FFF3E0);
                g.drawString(font, stats, 10, height - 15, 0xB0FFF3E0);
            }
            photoDrawn = stage.room != null && fade >= 1 && Math.abs(lookX) < 0.02f && Math.abs(lookY) < 0.02f;
            return;
        }
        for (var c : children()) if (c instanceof Renderable w) w.render(g, mx, my, delta);
        if (mode == Mode.TROPHIES) {
            trophies(g);
            return;
        }
        if (mode == Mode.MENU) {
            plate(g, mx, my);
            String version = "Minecraft " + SharedConstants.getCurrentVersion().name() + net.minecraft.client.resources.language.I18n.get("menu.modded");
            if (font.width(version) + font.width(COPYRIGHT) + 12 < width) g.drawString(font, version, 3, height - 10, 0xB0FFFFFF);
            g.drawString(font, COPYRIGHT, width - font.width(COPYRIGHT) - 2, height - 10, 0xB0FFFFFF);
        } else {
            Component help = hover != null && hover.prop().movable ? Component.translatable("stube.prop." + hover.prop().id) : Component.translatable("stube.decorate.help");
            int w = font.width(help);
            SmallButton.panel(g, (width - w) / 2 - 6, 8, (width + w) / 2 + 6, 24, 0xB81B130D);
            g.drawString(font, help, (width - w) / 2, 12, SmallButton.CREAM, false);
        }
        if (Util.getMillis() < noticeUntil) {
            int w = Math.min(width - 20, font.width(notice)), noteY = height - 58 - (rows - 1) * 22;
            SmallButton.panel(g, (width - w) / 2 - 6, noteY, (width + w) / 2 + 6, noteY + 16, 0xE01B130D);
            g.drawString(font, font.plainSubstrByWidth(notice, w), (width - w) / 2, noteY + 4, SmallButton.GOLD, false);
        }
        if (hover != null && mode == Mode.MENU) {
            List<Component> tip = tooltip(hover);
            markSeen(hover);
            if (!tip.isEmpty() && Util.getMillis() >= noticeUntil) info(g, tip);
        }
    }

    private void showPicture(GuiGraphics g) {
        g.fill(0, 0, width, height, 0xB0000000);
        Pictures.Frame f = Pictures.FRAMES[picture];
        if (f.texture == null) return;
        int h = height - 60, w = Math.round(h * f.ratio);
        if (w > width - 40) {
            w = width - 40;
            h = Math.round(w / f.ratio);
        }
        int x = (width - w) / 2, y = (height - 34 - h) / 2 + 4;
        g.fill(x - 5, y - 5, x + w + 5, y + h + 5, 0xFF2A1D13);
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFFC9A263);
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, f.texture, x, y, 0, 0, w, h, w, h);
        if (f.file != null) g.drawString(font, f.file.replace(".png", ""), x, y + h + 8, 0xFFC9B69C, false);
    }

    /** Describes what the mouse points at, below the picture instead of on top of it. */
    private void info(GuiGraphics g, List<Component> lines) {
        int w = 0;
        for (Component c : lines) w = Math.max(w, font.width(c));
        int h = lines.size() * 10 + 7, y = height - 40 - (rows - 1) * 22 - h, x = (width - w) / 2;
        SmallButton.panel(g, x - 8, y, x + w + 8, y + h, 0xD81B130D);
        for (int i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), (width - font.width(lines.get(i))) / 2, y + 4 + i * 10, 0xFFFFFFFF, false);
    }

    private void caption(GuiGraphics g) {
        if (stage.room == null) return;
        plate(g, -1, -1);
        if (timelineAt < 0) return;
        Trophy t = timeline.get(timelineAt);
        String title = t.title().getString(), sub = earned(stage.room.view, t);
        int w = Math.max(font.width(title), font.width(sub));
        SmallButton.panel(g, (width - w) / 2 - 12, height - 46, (width + w) / 2 + 12, height - 14, 0xD81B130D);
        g.drawString(font, title, (width - font.width(title)) / 2, height - 40, SmallButton.GOLD, false);
        g.drawString(font, sub, (width - font.width(sub)) / 2, height - 28, SmallButton.CREAM, false);
    }

    /** The menu runs at 60 frames. If it stays far below, take back some quality. */
    private void watchSpeed(long ms) {
        if (!Store.get().autoQuality || stage.fade() < 1 || !stage.idle() || !stage.worldsLoaded || ms <= 0 || ms > 400) return;
        slow += ms;
        if (++slowFrames < 90) return;
        if (slow / slowFrames > 24 && minecraft.isWindowActive() && minecraft.options.framerateLimit().get() >= 60) RoomRenderer.stuttering();
        slow = slowFrames = 0;
    }

    private boolean onPlate(double x, double y) { return stage.room != null && x > 8 && y > 8 && x < 8 + plateWidth() && y < 8 + plateHeight(); }

    private Component goal() {
        if (stage.room == null || stage.room.view.visiting != null || mode == Mode.REPLAY) return null;
        for (Trophy t : Trophy.values()) if (!stage.room.view.has(t)) return Component.translatable("stube.next", t.hint());
        return null;
    }

    private int plateHeight() { return goal() == null ? 32 : 43; }

    private int plateWidth() {
        return stage.room == null ? 118 : Math.max(118, Math.max(goal() == null ? 0 : font.width(goal()), Math.max(font.width(plateName()), font.width(plateStats(stage.room.view)))) + 16);
    }

    private static Component plateStats(RoomView v) { return Component.translatable("stube.plate.stats", v.hours, v.count(), Trophy.values().length); }

    private Component plateName() {
        String who = stage.visit != null ? stage.visit.visiting : minecraft.getUser().getName();
        return Component.translatable("stube.plate", who);
    }

    private void plate(GuiGraphics g, int mx, int my) {
        if (stage.room == null) return;
        RoomView v = stage.room.view;
        int w = plateWidth();
        int bottom = 8 + plateHeight();
        boolean hot = onPlate(mx, my);
        SmallButton.panel(g, 8, 8, 8 + w, bottom, hot ? 0xE0503520 : 0xB81B130D);
        g.drawString(font, plateName(), 15, 13, SmallButton.CREAM, false);
        int n = v.count(), all = Trophy.values().length;
        g.drawString(font, plateStats(v), 15, 24, 0xFFC9B69C, false);
        if (goal() != null) g.drawString(font, goal(), 15, 35, SmallButton.GOLD, false);
        g.fill(15, bottom - 5, 8 + w - 7, bottom - 3, 0x60FFFFFF);
        g.fill(15, bottom - 5, 15 + (w - 14) * n / all, bottom - 3, SmallButton.GOLD);
    }

    private void trophies(GuiGraphics g) {
        if (stage.room == null) return;
        RoomView v = stage.room.view;
        Trophy[] all = Trophy.values();
        int cols = width >= 300 ? 2 : 1, rows = (all.length + cols - 1) / cols, rh = Math.clamp((height - 60) / rows, 11, 22), cw = Math.min(232, (width - 30) / cols);
        int w = cols * cw + 16, h = rows * rh + 30, x0 = (width - w) / 2, y0 = Math.max(4, (height - h) / 2);
        g.fill(0, 0, width, height, 0x90000000);
        SmallButton.panel(g, x0, y0, x0 + w, y0 + h, 0xF01B130D);
        g.drawString(font, Component.translatable("stube.trophies", v.count(), all.length), x0 + 10, y0 + 9, SmallButton.GOLD, false);
        for (int i = 0; i < all.length; i++) {
            Trophy t = all[i];
            boolean has = v.has(t);
            int x = x0 + 8 + i / rows * cw, y = y0 + 24 + i % rows * rh;
            if (has) g.renderItem(new ItemStack(t.icon), x, y + (rh - 16) / 2);
            else g.drawString(font, "?", x + 5, y + (rh - 8) / 2, 0xFF9A8D7C, false);
            boolean two = rh >= 20;
            g.drawString(font, font.plainSubstrByWidth((has || two ? t.title() : t.hint()).getString(), cw - 26), x + 21, y + (two ? 2 : (rh - 8) / 2), has ? SmallButton.CREAM : 0xFFA89A88, false);
            if (two) g.drawString(font, font.plainSubstrByWidth(has ? earned(v, t) : t.hint().getString(), cw - 26), x + 21, y + 11, has ? 0xFFA8977F : 0xFF9A8D7C, false);
        }
    }

    private static Locale locale() { return Locale.forLanguageTag(net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected().replace('_', '-')); }

    private static String earned(RoomView v, Trophy t) {
        long time = v.time(t);
        String date = time <= 0 ? "" : DateFormat.getDateInstance(DateFormat.MEDIUM, locale()).format(new Date(time)), where = v.where(t);
        return where.isEmpty() ? date : date.isEmpty() ? where : date + " · " + where;
    }

    private List<Component> tooltip(Room.Target t) {
        List<Component> l = new ArrayList<>();
        RoomView v = stage.room.view;
        String id = t.id();
        if (t.trophy() != null) {
            if (v.has(t.trophy())) {
                l.add(t.trophy().title().copy().withStyle(ChatFormatting.GOLD));
                String e = earned(v, t.trophy());
                if (!e.isEmpty()) l.add(Component.literal(e).withStyle(ChatFormatting.GRAY));
                var totals = TrophyTracker.totals;
                if (stage.visit == null && t.trophy() == Trophy.DIAMOND && totals.diamonds() > 0) l.add(Component.translatable("stube.mined", totals.diamonds()).withStyle(ChatFormatting.AQUA));
                if (stage.visit == null && t.trophy() == Trophy.DRAGON && totals.dragons() > 0) l.add(Component.translatable("stube.slain", totals.dragons()).withStyle(ChatFormatting.LIGHT_PURPLE));
                if (stage.visit == null && t.trophy() == Trophy.JUKEBOX) l.add((Music.on() ? Music.title().copy() : Component.translatable("stube.music.click")).withStyle(ChatFormatting.AQUA));
                if (t.trophy() == Trophy.CUP) l.add(Component.translatable("stube.hours", v.hours).withStyle(ChatFormatting.YELLOW));
            } else {
                l.add(Component.literal("???").withStyle(ChatFormatting.GRAY));
                l.add(t.trophy().hint().copy().withStyle(ChatFormatting.GRAY));
            }
        } else if (stage.visit != null) {
            return l;
        } else if (id.startsWith("world:")) {
            int i = Integer.parseInt(id.substring(6));
            if (i < stage.worlds.size()) {
                LevelSummary s = stage.worlds.get(i).summary;
                l.add(Component.literal(s.getLevelName()).withStyle(ChatFormatting.GOLD));
                if (s.getLastPlayed() > 0) l.add(Component.translatable("stube.last", DateFormat.getDateInstance(DateFormat.MEDIUM, locale()).format(new Date(s.getLastPlayed()))).withStyle(ChatFormatting.GRAY));
                l.add(Component.translatable("stube.enter").withStyle(ChatFormatting.GRAY));
            } else if (i == stage.worlds.size() && stage.worldsLoaded) {
                l.add(Component.translatable(stage.worldCount > i ? "stube.allworlds" : "selectWorld.create"));
            }
        } else if (id.equals("recap")) {
            l.add(Component.translatable("stube.recap").withStyle(ChatFormatting.GOLD));
            l.add(Component.translatable("stube.recap.open").withStyle(ChatFormatting.GRAY));
        } else if (id.startsWith("picture:")) {
            if (Pictures.FRAMES[Integer.parseInt(id.substring(8))].texture != null) l.add(Component.translatable("stube.picture"));
        } else if (id.equals("you")) {
            l.add(Component.translatable("stube.you"));
        } else if (id.equals("books")) {
            l.add(Component.translatable("stube.allworlds"));
        } else if (id.equals("door")) {
            l.add(Component.translatable("menu.multiplayer"));
        } else if (id.startsWith("server:")) {
            int i = Integer.parseInt(id.substring(7));
            if (i < stage.servers.size()) {
                l.add(Component.literal(stage.servers.get(i).data.name).withStyle(ChatFormatting.GOLD));
                var st = ServerWatch.status(stage.servers.get(i).data.ip);
                if (st.state() == ServerWatch.State.ONLINE) l.add(Component.translatable("stube.online", st.online(), st.max()).withStyle(ChatFormatting.GREEN));
                else if (st.state() == ServerWatch.State.OFFLINE) l.add(Component.translatable("stube.offline").withStyle(ChatFormatting.RED));
                l.add(Component.translatable(minecraft.options.skipMultiplayerWarning ? "stube.join" : "menu.multiplayer").withStyle(ChatFormatting.GRAY));
            } else l.add(Component.translatable("menu.multiplayer"));
        }
        return l;
    }
}

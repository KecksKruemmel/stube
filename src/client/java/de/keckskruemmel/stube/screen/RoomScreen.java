package de.keckskruemmel.stube.screen;

import com.mojang.blaze3d.platform.InputConstants;
import de.keckskruemmel.stube.StubeClient;
import de.keckskruemmel.stube.data.RoomCode;
import de.keckskruemmel.stube.data.Store;
import de.keckskruemmel.stube.data.Trophy;
import de.keckskruemmel.stube.data.TrophyTracker;
import de.keckskruemmel.stube.render.RoomRenderState;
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
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;

/** The main menu. Extends the title screen, so other mods still recognise it as one. */
public final class RoomScreen extends TitleScreen {
    private enum Mode { MENU, DECORATE, TROPHIES, PHOTO }

    private static final Component COPYRIGHT = Component.translatable("title.credits");
    private final Stage stage = Stage.INSTANCE;
    private Mode mode = Mode.MENU;
    private Room.Target hover;
    private Prop dragging;
    private float grabX, grabZ;
    private float zoom, zoomGoal, lookX, lookY;
    private long lastFrame;
    private boolean photoDrawn;
    private Matrix4f projection = new Matrix4f(), view = new Matrix4f();
    private String notice = "";
    private long noticeUntil;
    private boolean loaded;

    public RoomScreen() { super(false); }

    // ---------------------------------------------------------------- widgets

    @Override
    protected void init() {
        if (!loaded) {
            loaded = true;
            stage.refresh();
            stage.markDirty();
        }
        build();
    }

    private void build() {
        clearWidgets();
        if (mode == Mode.PHOTO) return;
        List<AbstractWidget> row = new ArrayList<>();
        if (mode == Mode.DECORATE) {
            Store s = Store.get();
            row.add(button(choice("stube.wall", "stube.wall." + Room.WALLS[Math.floorMod(s.wall, Room.WALLS.length)].id()), b -> style(() -> s.wall = next(s.wall, Room.WALLS.length))));
            row.add(button(choice("stube.floor", "stube.floor." + Room.FLOORS[Math.floorMod(s.floor, Room.FLOORS.length)].id()), b -> style(() -> s.floor = next(s.floor, Room.FLOORS.length))));
            row.add(button(choice("stube.fabric", "color.minecraft." + color(s.sofa)), b -> style(() -> s.sofa = next(s.sofa, Room.SOFAS.length))));
            row.add(button(choice("stube.light", "stube.light." + Math.floorMod(s.light, 4)), b -> style(() -> s.light = next(s.light, 4))));
            row.add(button(Component.translatable("stube.reset"), b -> style(() -> s.furniture.clear())));
            row.add(button(Component.translatable("gui.done"), b -> { mode = Mode.MENU; rebuildWidgets(); }));
        } else if (stage.visit != null) {
            row.add(button(Component.translatable("stube.photo"), b -> photo()));
            row.add(button(Component.translatable("stube.home"), b -> { stage.visit = null; stage.markDirty(); rebuildWidgets(); }));
        } else {
            row.add(button(Component.translatable("menu.singleplayer"), b -> minecraft.setScreen(new SelectWorldScreen(this))));
            AbstractWidget multi = button(Component.translatable("menu.multiplayer"), b -> multiplayer());
            multi.active = minecraft.allowsMultiplayer();
            row.add(multi);
            row.add(button(Component.translatable("menu.options"), b -> minecraft.setScreen(new OptionsScreen(this, minecraft.options))));
            if (FabricLoader.getInstance().isModLoaded("modmenu")) row.add(button(Component.translatable("stube.mods"), b -> openModMenu()));
            row.add(button(Component.translatable("stube.decorate"), b -> { mode = Mode.DECORATE; zoomGoal = 0; rebuildWidgets(); }));
            row.add(button(Component.translatable("menu.quit"), b -> minecraft.stop()));

            int y = 8;
            for (AbstractWidget w : List.of(
                button(Component.translatable("stube.photo"), b -> photo()),
                button(Component.translatable("stube.share"), b -> share()),
                button(Component.translatable("stube.visit"), b -> visit()),
                button(Component.translatable("stube.classic"), b -> classic()))) {
                w.setWidth(72);
                w.setHeight(16);
                w.setPosition(width - 80, y);
                y += 19;
                addRenderableWidget(w);
            }
        }
        int gap = 4, max = (width - 16 - gap * (row.size() - 1)) / row.size(), total = -gap;
        for (AbstractWidget w : row) {
            w.setWidth(Mth.clamp(font.width(w.getMessage()) + 18, Math.min(64, max), max));
            total += w.getWidth() + gap;
        }
        int x = (width - total) / 2;
        for (AbstractWidget w : row) {
            w.setPosition(x, height - 34);
            x += w.getWidth() + gap;
            addRenderableWidget(w);
        }
    }

    private static int next(int v, int n) { return (Math.floorMod(v, n) + 1) % n; }

    private static String color(int sofa) {
        String id = Room.SOFAS[Math.floorMod(sofa, Room.SOFAS.length)].id();
        return id.equals("gray") ? "light_gray" : id.equals("black") ? "gray" : id;
    }

    private static Component choice(String label, String value) {
        return Component.translatable(label).append(": ").append(Component.translatable(value));
    }

    private SmallButton button(Component text, java.util.function.Consumer<SmallButton> action) { return new SmallButton(0, 0, 80, 20, text, action); }

    private void style(Runnable change) {
        change.run();
        Store.get().save();
        stage.markDirty();
        rebuildWidgets();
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

    private void classic() {
        Store.get().enabled = false;
        Store.get().save();
        minecraft.setScreen(new TitleScreen());
    }

    private void photo() {
        mode = Mode.PHOTO;
        photoDrawn = false;
        zoomGoal = zoom = 0;
        rebuildWidgets();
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
        rebuildWidgets();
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
        if (id.startsWith("world:")) {
            int i = Integer.parseInt(id.substring(6));
            if (i < stage.worlds.size()) {
                LevelSummary s = stage.worlds.get(i).summary;
                if (s.primaryActionActive()) minecraft.createWorldOpenFlows().openWorld(s.getLevelId(), () -> minecraft.setScreen(new RoomScreen()));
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

        projection = new Matrix4f().perspective((float) half * 2, aspect, 0.1f, 60);
        float yaw = lookX * (3.5f + 23 * zoom), pitch = 8.5f + lookY * (2 + 13 * zoom);
        view = new Matrix4f().rotateX((float) Math.toRadians(pitch)).rotateY((float) Math.toRadians(yaw)).translate(-(4.5f + lookX * 0.45f), -(2.62f - lookY * 0.12f), -9.35f);
    }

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

    private float[] floorPoint(double mx, double my) {
        Vector3f[] r = ray(mx, my);
        if (r[1].y > -0.02f) return null;
        float t = -r[0].y / r[1].y;
        return new float[]{r[0].x + r[1].x * t, r[0].z + r[1].z * t};
    }

    // ---------------------------------------------------------------- input

    private boolean overWidget(double mx, double my) {
        return children().stream().anyMatch(c -> c.isMouseOver(mx, my));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (mode == Mode.TROPHIES) {
            mode = Mode.MENU;
            rebuildWidgets();
            return true;
        }
        for (var c : new ArrayList<>(children())) if (c.mouseClicked(e, twice)) { setFocused(c); return true; }
        if (e.button() != 0 || mode == Mode.PHOTO) return false;
        if (mode == Mode.MENU) {
            if (e.x() < plateWidth() + 8 && e.y() < 40 && e.x() > 8 && e.y() > 8) {
                mode = Mode.TROPHIES;
                rebuildWidgets();
                return true;
            }
            if (e.y() > height - 11 && e.x() > width - font.width(COPYRIGHT) - 2) {
                minecraft.setScreen(new CreditsAndAttributionScreen(this));
                return true;
            }
            Room.Target t = pick(e.x(), e.y(), false);
            if (t != null) {
                click(t);
                return true;
            }
            return false;
        }
        Room.Target t = pick(e.x(), e.y(), true);
        float[] f = t == null ? null : floorPoint(e.x(), e.y());
        if (f != null) {
            dragging = t.prop();
            grabX = dragging.place.x - f[0];
            grabZ = dragging.place.z - f[1];
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (dragging == null) return super.mouseDragged(e, dx, dy);
        float[] f = floorPoint(e.x(), e.y());
        if (f != null) place(dragging, f[0] + grabX, f[1] + grabZ);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (dragging == null) return super.mouseReleased(e);
        dragging = null;
        persist();
        return true;
    }

    /** Snaps to a small grid and keeps the whole piece inside the walls. */
    private static void place(Prop p, float x, float z) {
        double a = Math.toRadians(p.place.yaw), c = Math.abs(Math.cos(a)), s = Math.abs(Math.sin(a));
        float ex = (float) (p.halfW * c + p.halfD * s) + 0.1f, ez = (float) (p.halfW * s + p.halfD * c) + 0.1f;
        x = Math.round(x * 16) / 16f;
        z = Math.round(z * 16) / 16f;
        p.place.x = Mth.clamp(x, Math.min(ex, Room.W / 2), Math.max(Room.W - ex, Room.W / 2));
        p.place.z = Mth.clamp(z, Math.min(ez, Room.D / 2), Math.max(Room.D - ez, Room.D / 2));
    }

    private void rotate(Prop p, int steps) {
        p.place.yaw = Mth.wrapDegrees(Math.round(p.place.yaw / 15f) * 15 + steps * 15);
        place(p, p.place.x, p.place.z);
        if (dragging == null) persist();
    }

    private void persist() {
        if (stage.room == null) return;
        for (Prop p : stage.room.props) if (p.movable) Store.get().furniture.put(p.id, p.place.copy());
        Store.get().save();
        stage.markDirty();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double h, double v) {
        if (mode == Mode.DECORATE) {
            Prop p = dragging != null ? dragging : hover == null ? null : hover.prop();
            if (p != null && p.movable) rotate(p, v > 0 ? 1 : -1);
            return true;
        }
        if (mode == Mode.MENU) zoomGoal = Mth.clamp(zoomGoal + (float) v * 0.2f, 0, 1);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == InputConstants.KEY_ESCAPE && mode != Mode.MENU) {
            mode = Mode.MENU;
            rebuildWidgets();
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
        // The frame drawn last is still in the main target at this point.
        if (mode == Mode.PHOTO && photoDrawn) {
            Screenshot.grab(minecraft.gameDirectory, minecraft.getMainRenderTarget(), msg -> minecraft.execute(() -> say(msg)));
            mode = Mode.MENU;
            rebuildWidgets();
        }
    }

    @Override public void removed() {}
    @Override public void added() {}

    // ---------------------------------------------------------------- drawing

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0xFF0B0806);
        camera(mx, my);
        stage.update();
        boolean free = mode != Mode.PHOTO && mode != Mode.TROPHIES && !overWidget(mx, my);
        hover = dragging != null || !free ? null : pick(mx, my, mode == Mode.DECORATE);
        String hot = dragging != null ? dragging.id : hover == null ? null : hover.id();
        if (mode == Mode.MENU && hover != null && hover.prop().movable && hover.id().equals(hover.prop().id) && hover.trophy() == null) hot = null;
        if (stage.room != null) g.guiRenderState.submitPicturesInPictureState(new RoomRenderState(width, height, projection, view, stage, hot, lookX, lookY));
        float fade = stage.fade();
        g.nextStratum();
        if (fade < 1) g.fill(0, 0, width, height, (int) ((1 - fade) * 255) << 24 | 0x0B0806);
        if (mode == Mode.PHOTO) {
            photoDrawn = stage.room != null && fade >= 1 && Math.abs(lookX) < 0.02f && Math.abs(lookY) < 0.02f;
            return;
        }
        for (var c : children()) if (c instanceof AbstractWidget w) w.render(g, mx, my, delta);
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
            Component help = Component.translatable("stube.decorate.help");
            int w = font.width(help);
            SmallButton.panel(g, (width - w) / 2 - 6, 8, (width + w) / 2 + 6, 24, 0xB81B130D);
            g.drawString(font, help, (width - w) / 2, 12, SmallButton.CREAM, false);
        }
        if (Util.getMillis() < noticeUntil) {
            int w = Math.min(width - 20, font.width(notice));
            SmallButton.panel(g, (width - w) / 2 - 6, height - 58, (width + w) / 2 + 6, height - 42, 0xE01B130D);
            g.drawString(font, font.plainSubstrByWidth(notice, w), (width - w) / 2, height - 54, SmallButton.GOLD, false);
        }
        if (hover != null && mode == Mode.MENU) {
            List<Component> tip = tooltip(hover);
            markSeen(hover);
            if (!tip.isEmpty()) g.setTooltipForNextFrame(font, tip, Optional.empty(), mx, my);
        }
    }

    private int plateWidth() {
        return stage.room == null ? 118 : Math.max(118, Math.max(font.width(plateName()), font.width(plateStats(stage.room.view))) + 16);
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
        boolean hot = mx > 8 && my > 8 && mx < 8 + w && my < 40;
        SmallButton.panel(g, 8, 8, 8 + w, 40, hot ? 0xE0503520 : 0xB81B130D);
        g.drawString(font, plateName(), 15, 13, SmallButton.CREAM, false);
        int n = v.count(), all = Trophy.values().length;
        g.drawString(font, plateStats(v), 15, 24, 0xFFC9B69C, false);
        g.fill(15, 35, 8 + w - 7, 37, 0x60FFFFFF);
        g.fill(15, 35, 15 + (w - 14) * n / all, 37, SmallButton.GOLD);
    }

    private void trophies(GuiGraphics g) {
        if (stage.room == null) return;
        RoomView v = stage.room.view;
        Trophy[] all = Trophy.values();
        int cols = width >= 380 ? 2 : 1, rows = (all.length + cols - 1) / cols, rh = Math.clamp((height - 60) / rows, 11, 22), cw = Math.min(232, (width - 30) / cols);
        int w = cols * cw + 16, h = rows * rh + 30, x0 = (width - w) / 2, y0 = Math.max(4, (height - h) / 2);
        g.fill(0, 0, width, height, 0x90000000);
        SmallButton.panel(g, x0, y0, x0 + w, y0 + h, 0xF01B130D);
        g.drawString(font, Component.translatable("stube.trophies", v.count(), all.length), x0 + 10, y0 + 9, SmallButton.GOLD, false);
        for (int i = 0; i < all.length; i++) {
            Trophy t = all[i];
            boolean has = v.has(t);
            int x = x0 + 8 + i / rows * cw, y = y0 + 24 + i % rows * rh;
            if (has) g.renderItem(new ItemStack(t.icon), x, y + (rh - 16) / 2);
            else g.drawString(font, "?", x + 5, y + (rh - 8) / 2, 0xFF6F6254, false);
            boolean two = rh >= 20;
            g.drawString(font, font.plainSubstrByWidth((has || two ? t.title() : t.hint()).getString(), cw - 26), x + 21, y + (two ? 2 : (rh - 8) / 2), has ? SmallButton.CREAM : 0xFF8A7E70, false);
            if (two) g.drawString(font, font.plainSubstrByWidth(has ? earned(v, t) : t.hint().getString(), cw - 26), x + 21, y + 11, has ? 0xFFA8977F : 0xFF6F6254, false);
        }
    }

    private static String earned(RoomView v, Trophy t) {
        long time = v.time(t);
        String date = time <= 0 ? "" : DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(time)), where = v.where(t);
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
                if (t.trophy() == Trophy.CUP) l.add(Component.translatable("stube.hours", v.hours).withStyle(ChatFormatting.YELLOW));
            } else {
                l.add(Component.literal("???").withStyle(ChatFormatting.GRAY));
                l.add(t.trophy().hint().copy().withStyle(ChatFormatting.DARK_GRAY));
            }
        } else if (stage.visit != null) {
            return l;
        } else if (id.startsWith("world:")) {
            int i = Integer.parseInt(id.substring(6));
            if (i < stage.worlds.size()) {
                LevelSummary s = stage.worlds.get(i).summary;
                l.add(Component.literal(s.getLevelName()).withStyle(ChatFormatting.GOLD));
                if (s.getLastPlayed() > 0) l.add(Component.translatable("stube.last", DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(s.getLastPlayed()))).withStyle(ChatFormatting.GRAY));
                l.add(Component.translatable("stube.enter").withStyle(ChatFormatting.DARK_GRAY));
            } else if (i == stage.worlds.size() && stage.worldsLoaded) {
                l.add(Component.translatable(stage.worldCount > i ? "stube.allworlds" : "selectWorld.create"));
            }
        } else if (id.equals("books")) {
            l.add(Component.translatable("stube.allworlds"));
        } else if (id.equals("door")) {
            l.add(Component.translatable("menu.multiplayer"));
        } else if (id.startsWith("server:")) {
            int i = Integer.parseInt(id.substring(7));
            if (i < stage.servers.size()) {
                l.add(Component.literal(stage.servers.get(i).data.name).withStyle(ChatFormatting.GOLD));
                l.add(Component.translatable("stube.join").withStyle(ChatFormatting.DARK_GRAY));
            } else l.add(Component.translatable("menu.multiplayer"));
        }
        return l;
    }
}

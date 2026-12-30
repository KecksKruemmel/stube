package de.keckskruemmel.stube.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.keckskruemmel.stube.StubeClient;
import de.keckskruemmel.stube.data.Store;
import de.keckskruemmel.stube.data.TrophyTracker;
import de.keckskruemmel.stube.data.WorldSnapshot;
import de.keckskruemmel.stube.scene.Baker;
import de.keckskruemmel.stube.scene.Daylight;
import de.keckskruemmel.stube.scene.Geo;
import de.keckskruemmel.stube.scene.Prop;
import de.keckskruemmel.stube.scene.Room;
import de.keckskruemmel.stube.scene.RoomView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.level.storage.LevelSummary;

import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Keeps the finished room between visits to the menu and rebuilds it in the background when something changes. */
public final class Stage {
    public static final Stage INSTANCE = new Stage();

    public static final class World {
        public final LevelSummary summary;
        public StaticMesh model;
        public FaviconTexture icon;
        public float spin, lift;
        private long last;
        World(LevelSummary summary) { this.summary = summary; }

        /** Turns while pointed at, then glides back. */
        void turn(boolean on, long now) {
            float dt = Math.min(0.1f, (now - last) / 1000f);
            last = now;
            lift += ((on ? 1 : 0) - lift) * Math.min(1, dt * 9);
            if (on) spin = (spin + dt * 0.7f) % ((float) Math.PI * 2);
            else spin += ((spin > Math.PI ? (float) Math.PI * 2 : 0) - spin) * Math.min(1, dt * 6);
        }
    }

    public static final class Server {
        public final ServerData data;
        public final FaviconTexture icon;
        Server(ServerData data, FaviconTexture icon) { this.data = data; this.icon = icon; }
    }

    private record Baked(Room room, float[][] colors) {}

    public Room room;
    public final List<World> worlds = new ArrayList<>();
    public final List<Server> servers = new ArrayList<>();
    public boolean worldsLoaded;
    public RoomView visit;
    private CompletableFuture<Baked> pending;
    private boolean dirty = true;
    private TextureAtlasSprite atlasMarker;
    private long readyAt;
    private int loadId;

    private Stage() {}

    /** Only trophies up to this time are shown, used by the time lapse. */
    public long replay = Long.MAX_VALUE;
    /** Until when the player waves and the wolf is happy. */
    public long waving, petted;

    public void markDirty() { dirty = true; }
    public boolean idle() { return !dirty && pending == null; }

    /** 0 to 1 after the first room is ready. */
    public float fade() { return room == null ? 0 : Math.min(1, (Util.getMillis() - readyAt) / 700f); }

    public TextureAtlas atlas() { return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS); }

    public TextureAtlasSprite sprite(String name) { return atlas().getSprite(Identifier.withDefaultNamespace(name)); }

    /** Reloads worlds, servers and achievements. Called whenever the menu opens. */
    public void refresh() {
        Minecraft mc = Minecraft.getInstance();
        int id = ++loadId;
        ServerList list = new ServerList(mc);
        list.load();
        for (Server s : servers) s.icon.close();
        servers.clear();
        de.keckskruemmel.stube.data.Pictures.refresh();
        for (int i = 0; i < Math.min(6, list.size()); i++) {
            ServerData d = list.get(i);
            FaviconTexture icon = FaviconTexture.forServer(mc.getTextureManager(), "stube/" + d.ip);
            if (d.getIconBytes() != null) {
                try {
                    icon.upload(NativeImage.read(d.getIconBytes()));
                } catch (Exception e) {
                    StubeClient.LOG.debug("Unusable server icon", e);
                }
            }
            servers.add(new Server(d, icon));
        }
        CompletableFuture<List<LevelSummary>> loading;
        try {
            loading = mc.getLevelSource().loadLevelSummaries(mc.getLevelSource().findLevelCandidates());
        } catch (Exception e) {
            StubeClient.LOG.warn("Could not list worlds", e);
            loading = CompletableFuture.completedFuture(List.of());
        }
        loading.exceptionally(e -> List.of()).thenAccept(found -> {
            List<LevelSummary> sorted = new ArrayList<>(found);
            sorted.sort(null);
            Map<String, String> names = new HashMap<>();
            for (LevelSummary s : sorted) names.put(s.getLevelId(), s.getLevelName());
            List<LevelSummary> shown = sorted.subList(0, Math.min(sorted.size(), sorted.size() > Room.COLS * Room.ROWS ? Room.COLS * Room.ROWS - 1 : Room.COLS * Room.ROWS));
            List<WorldSnapshot> models = shown.stream().map(s -> WorldSnapshot.load(s.getLevelId())).toList();
            mc.execute(() -> { if (id == loadId) install(shown, models, sorted.size()); });
            TrophyTracker.scanSaves(mc.getLevelSource().getBaseDir(), mc.getUser().getProfileId(), names).whenComplete((v, e) -> {
                if (e != null) StubeClient.LOG.warn("Could not scan saves", e);
                if (Boolean.TRUE.equals(v)) mc.execute(this::markDirty);
            });
        });
    }

    /** Keeps the numbers on the door up to date. */
    public void watchServers() {
        de.keckskruemmel.stube.data.ServerWatch.tick(servers.stream().map(s -> s.data).toList(), fresh -> {
            for (Server s : servers) if (s.data.ip.equals(fresh.ip) && !s.icon.isClosed() && fresh.getIconBytes() != null) {
                try {
                    s.icon.upload(NativeImage.read(fresh.getIconBytes()));
                } catch (Exception e) {
                    StubeClient.LOG.debug("Unusable server icon", e);
                }
            }
        });
    }

    public int worldCount;

    private void install(List<LevelSummary> shown, List<WorldSnapshot> models, int total) {
        for (World w : worlds) {
            if (w.model != null) w.model.close();
            if (w.icon != null) w.icon.close();
        }
        worlds.clear();
        worldCount = total;
        for (int i = 0; i < shown.size(); i++) {
            World w = new World(shown.get(i));
            try {
                if (models.get(i) != null) w.model = models.get(i).mesh();
                else if (Files.isRegularFile(w.summary.getIcon())) {
                    w.icon = FaviconTexture.forWorld(Minecraft.getInstance().getTextureManager(), "stube/" + w.summary.getLevelId());
                    try (InputStream in = Files.newInputStream(w.summary.getIcon())) {
                        w.icon.upload(NativeImage.read(in));
                    }
                }
            } catch (Exception e) {
                StubeClient.LOG.warn("No model for world {}", w.summary.getLevelId(), e);
            }
            worlds.add(w);
        }
        worldsLoaded = true;
    }

    /** Runs on the render thread once per frame. */
    public void update() {
        TextureAtlasSprite marker = sprite("block/white_concrete");
        if (marker == atlas().missingSprite()) return;
        if (marker != atlasMarker) {
            // Resource packs moved every texture, so meshes made before are useless.
            boolean first = atlasMarker == null;
            atlasMarker = marker;
            dirty = true;
            if (!first) {
                for (World w : worlds) if (w.model != null) { w.model.close(); w.model = null; }
                if (room != null) for (Prop p : room.props) upload(p);
                refresh();
            }
        }
        if (room != null && room.daylight != Daylight.now(room.view.light)) dirty = true;
        if (pending != null && pending.isDone()) {
            CompletableFuture<Baked> done = pending;
            pending = null;
            try {
                install(done.join());
            } catch (Exception e) {
                StubeClient.LOG.error("Could not build the room", e);
            }
        }
        if (dirty && pending == null) {
            dirty = false;
            RoomView show = visit != null ? visit : RoomView.own();
            if (visit == null) show.until = replay;
            Room next = new Room(show, Daylight.now(visit != null ? visit.light : Store.get().light));
            pending = CompletableFuture.supplyAsync(() -> new Baked(next, Baker.bake(next.props, next.daylight.setup(next.view))), Util.backgroundExecutor());
        }
    }

    private void install(Baked baked) {
        Room old = room;
        for (int i = 0; i < baked.room.props.size(); i++) {
            Prop p = baked.room.props.get(i);
            p.colors = baked.colors[i];
            upload(p);
            // Something may have been moved while the light was computed.
            if (p.movable && baked.room.view.visiting == null) p.place.set(RoomView.saved(p.id));
        }
        if (room == null) readyAt = Util.getMillis();
        room = baked.room;
        if (old != null) old.props.forEach(Prop::closeMeshes);
    }

    private void upload(Prop p) {
        p.closeMeshes();
        p.mesh = mesh(p, atlas(), false);
        if (p.geo.quads.stream().anyMatch(q -> q.translucent)) p.glass = mesh(p, atlas(), true);
    }

    private static StaticMesh mesh(Prop p, TextureAtlas atlas, boolean translucent) {
        Map<String, TextureAtlasSprite> sprites = new HashMap<>();
        return StaticMesh.build(translucent, p.geo.quads.size(), out -> {
            for (int i = 0; i < p.geo.quads.size(); i++) {
                Geo.Quad q = p.geo.quads.get(i);
                if (q.translucent != translucent) continue;
                quad(out, q, sprites.computeIfAbsent(q.sprite, n -> atlas.getSprite(Identifier.withDefaultNamespace(n))), p.colors, i * 12, translucent ? 110 : 255);
            }
        });
    }

    private static void quad(VertexConsumer out, Geo.Quad q, TextureAtlasSprite s, float[] c, int o, int alpha) {
        // Split along the darker diagonal, so shadows in corners stay round.
        float d0 = c[o] + c[o + 6], d1 = c[o + 3] + c[o + 9];
        int first = d0 >= d1 ? 0 : 1;
        for (int n = 0; n < 4; n++) {
            int k = n + first & 3;
            out.addVertex(q.p[k * 3], q.p[k * 3 + 1], q.p[k * 3 + 2])
                .setColor((int) ((q.rgb >> 16 & 255) * c[o + k * 3]), (int) ((q.rgb >> 8 & 255) * c[o + k * 3 + 1]), (int) ((q.rgb & 255) * c[o + k * 3 + 2]), alpha)
                .setUv(s.getU(q.uv[k * 2]), s.getV(q.uv[k * 2 + 1])).setLight(0xF000F0).setNormal(q.nx, q.ny, q.nz);
        }
    }
}

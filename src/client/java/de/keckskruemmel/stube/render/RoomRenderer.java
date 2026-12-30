package de.keckskruemmel.stube.render;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import de.keckskruemmel.stube.data.Store;
import de.keckskruemmel.stube.data.Trophy;
import de.keckskruemmel.stube.data.WorldSnapshot;
import de.keckskruemmel.stube.scene.Daylight;
import de.keckskruemmel.stube.scene.Prop;
import de.keckskruemmel.stube.scene.Room;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.gui.render.state.BlitRenderState;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.animal.fish.TropicalFishSmallModel;
import net.minecraft.client.model.animal.wolf.WolfModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.PerspectiveProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.TropicalFishRenderState;
import net.minecraft.client.renderer.entity.state.WolfRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.dimension.DimensionType;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

import java.util.function.Supplier;

/** Draws the room with a real perspective into a texture, twice as large as needed, then scales it down for smooth edges. */
public final class RoomRenderer extends PictureInPictureRenderer<RoomRenderState> {
    private static final int LIGHT = 0xF000F0;
    private static final Identifier WOLF = Identifier.withDefaultNamespace("textures/entity/wolf/wolf_tame.png");
    private static final Identifier COLLAR = Identifier.withDefaultNamespace("textures/entity/wolf/wolf_collar.png");
    private static final Identifier FISH = Identifier.withDefaultNamespace("textures/entity/fish/tropical_a.png");
    private static final Identifier ARMOR = Identifier.withDefaultNamespace("textures/entity/equipment/humanoid/netherite.png");
    private static final Identifier LEGGINGS = Identifier.withDefaultNamespace("textures/entity/equipment/humanoid_leggings/netherite.png");

    private final PerspectiveProjectionMatrixBuffer projection = new PerspectiveProjectionMatrixBuffer("Stube");
    private static final RoomShader SHADER = new RoomShader();
    /** Everything is drawn relative to the camera, otherwise transparent layers sort wrong. */
    private static final Vector3f EYE = new Vector3f();
    private int outW, outH;
    private GpuBuffer dimLights;
    private float dimmed;
    private PlayerModel wide, slim;
    private WolfModel wolf;
    private TropicalFishSmallModel fish;
    private HumanoidModel<HumanoidRenderState> head, chest, legs, feet;
    private Object modelSource;
    private Supplier<PlayerSkin> ownSkin;
    private String visitorName;
    private Supplier<PlayerSkin> visitorSkin;

    public RoomRenderer(MultiBufferSource.BufferSource source) { super(source); }

    @Override public Class<RoomRenderState> getRenderStateClass() { return RoomRenderState.class; }
    @Override protected String getTextureLabel() { return "stube room"; }

    @Override
    public void prepare(RoomRenderState state, GuiRenderState gui, int guiScale) {
        outW = state.x1() * guiScale;
        outH = state.y1() * guiScale;
        super.prepare(state, gui, guiScale);
    }

    @Override
    protected void blitTexture(RoomRenderState state, GuiRenderState gui) {
        gui.submitBlitToCurrentLayer(new BlitRenderState(RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA,
            TextureSetup.singleTexture(((de.keckskruemmel.stube.mixin.PictureRendererAccessor) (Object) this).stube$textureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)),
            state.pose(), 0, 0, state.x1(), state.y1(), 0, 1, 1, 0, -1, null, null));
    }

    @Override
    protected void renderToTexture(RoomRenderState state, PoseStack ignored) {
        Minecraft mc = Minecraft.getInstance();
        Stage stage = state.stage();
        Room room = stage.room;
        if (room == null) return;
        models(mc);
        GpuTextureView finalColor = RenderSystem.outputColorTextureOverride, finalDepth = RenderSystem.outputDepthTextureOverride;
        float now = (Util.getMillis() % 3_600_000L) / 1000f;
        state.view().originAffine(EYE);
        SHADER.begin(outW, outH);
        RenderSystem.setProjectionMatrix(projection.getBuffer(state.projection()), ProjectionType.PERSPECTIVE);
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.set(state.view()).translate(EYE);
        mc.gameRenderer.getLighting().updateLevel(DimensionType.CardinalLightType.DEFAULT);
        mc.gameRenderer.getLighting().setupFor(Lighting.Entry.LEVEL);
        try {
            String hover = state.hover() == null ? "" : state.hover();
            // Furniture first, it hides much of the walls behind it.
            for (int i = room.props.size() - 1; i >= 0; i--) { Prop p = room.props.get(i); p.mesh.draw(propMatrix(state.view(), p), p.movable && hover.equals(p.id) ? 1.16f : 1); }
            worlds(stage, state, hover);
            float time = now;
            dynamic(stage, room, time);
            bufferSource.endBatch();
            items(mc, room, hover, time);
            figures(mc, room, state, time);
            posters(mc, stage, hover);
            pictures(stage, hover);
            notes(mc, room, time);
            labels(mc, stage, room, hover, time);
            bufferSource.endBatch();
            for (Prop p : room.props) if (p.glass != null) p.glass.draw(propMatrix(state.view(), p), 1);
        } finally {
            mv.popMatrix();
            RenderSystem.outputColorTextureOverride = finalColor;
            RenderSystem.outputDepthTextureOverride = finalDepth;
        }
        SHADER.finish(finalColor, state.projection(), state.view(), EYE, room, now);
    }

    private static Matrix4f propMatrix(Matrix4f view, Prop p) {
        return new Matrix4f(view).translate(p.place.x, 0, p.place.z).rotateY((float) Math.toRadians(p.place.yaw));
    }

    private static PoseStack camera() {
        PoseStack pose = new PoseStack();
        pose.translate(-EYE.x, -EYE.y, -EYE.z);
        return pose;
    }

    /** Frees the large textures while playing. */
    public static void release() { SHADER.freeTargets(); }

    private static PoseStack at(Prop p) {
        PoseStack pose = camera();
        pose.translate(p.place.x, 0, p.place.z);
        pose.mulPose(Axis.YP.rotationDegrees(p.place.yaw));
        return pose;
    }

    // ---------------------------------------------------------------- worlds

    public static float[] cell(int i) {
        return new float[]{Room.SHELF_X + (i % Room.COLS + 0.5f) * Room.CELL_W, Room.CELL_Y + (Room.ROWS - 1 - i / Room.COLS) * Room.CELL_H + 0.036f};
    }

    private void worlds(Stage stage, RoomRenderState state, String hover) {
        if (stage.visit != null) return;
        for (int i = 0; i < stage.worlds.size(); i++) {
            Stage.World w = stage.worlds.get(i);
            float[] c = cell(i);
            boolean hot = hover.equals("world:" + i);
            if (w.model != null) {
                w.turn(hot, Util.getMillis());
                float k = w.lift, s = Mth.lerp(k, 0.56f, 0.60f) / WorldSnapshot.SIZE;
                float light = switch (stage.room.daylight) { case DAY -> 1; case EVENING -> 0.94f; case NIGHT -> 0.86f; };
                w.model.draw(new Matrix4f(state.view()).translate(c[0], c[1] + 0.005f + 0.06f * k, Mth.lerp(k, 0.48f, 0.54f)).rotateY(-0.35f + w.spin).scale(s), light * (1 + 0.14f * k));
            } else if (w.icon != null) {
                PoseStack pose = camera();
                pose.translate(c[0], c[1] + 0.36f, 0.42f);
                pose.mulPose(Axis.XP.rotationDegrees(-8));
                picture(pose, w.icon.textureLocation(), 0.62f, 0.62f, hot ? 1 : 0.88f, true);
            }
        }
    }

    // ---------------------------------------------------------------- moving things without a mesh

    private static final String[] ANIMATED = {"block/nether_portal", "block/water_still", "block/campfire_log_lit", "block/lava_still"};

    private void dynamic(Stage stage, Room room, float time) {
        VertexConsumer out = bufferSource.getBuffer(RenderTypes.cutoutMovingBlock());
        TextureAtlasSprite fire = stage.sprite("block/campfire_fire");
        float flick = 0.94f + 0.06f * Mth.sin(time * 9) * Mth.sin(time * 5.3f);
        for (int i = 0; i < 2; i++) {
            float a = i == 0 ? 0.35f : -0.35f;
            float dx = Mth.sin(a) * 0.4f, dz = Mth.cos(a) * 0.4f;
            sheet(out, fire, 8.58f - dx, 0.16f, 3.2f - dz, 8.58f + dx, 3.2f + dz, 0.78f, flick);
            sheet(out, fire, 8.58f + dx, 0.16f, 3.2f + dz, 8.58f - dx, 3.2f - dz, 0.78f, flick);
        }
        // Sodium only animates textures that were asked for recently.
        for (String n : ANIMATED) stage.sprite(n);
        TextureAtlasSprite white = stage.sprite("block/white_concrete");
        if (Daylight.winter()) {
            float bright = room.daylight == Daylight.NIGHT ? 0.62f : 1;
            for (int i = 0; i < 70; i++) {
                float sx = frac(i * 0.6180339f), sp = 0.25f + frac(i * 0.37f) * 0.25f, z = -0.7f - frac(i * 0.733f) * 3;
                float y = 4.2f - frac(i * 0.911f + time * sp * 0.25f) * 4.2f;
                float x = 5.6f + sx * 4.6f + Mth.sin(time * 0.7f + i) * 0.12f, s = 0.014f + frac(i * 0.29f) * 0.014f;
                dot(out, white, x, y, z, s, 0xF4F8FF, bright);
            }
        }
        if (Daylight.newYear() && room.daylight != Daylight.DAY) for (int k = 0; k < 3; k++) fireworks(out, white, time + k * 1.37f, k);
        // Bubbles in the aquarium
        Prop tank = room.byId.get("aquarium");
        if (tank != null) {
            Vector3f v = new Vector3f();
            for (int i = 0; i < 7; i++) {
                float t = frac(time * 0.28f + i * 0.143f);
                tank.toWorld(-0.36f + Mth.sin(time * 2 + i) * 0.02f, 0.72f + t * 0.33f, 0, v);
                dot(out, white, v.x, v.y, v.z, 0.008f + 0.004f * (i & 1), 0xE8FBFF, 1);
            }
        }
    }

    private void fireworks(VertexConsumer out, TextureAtlasSprite white, float time, int k) {
        float period = 3.4f, t = time % period;
        int seed = (int) (time / period) * 31 + k * 7;
        float x = 6.6f + frac(seed * 0.618f) * 3.2f, y = 2.5f + frac(seed * 0.377f) * 1.5f, z = -6;
        int[] colors = {0xFF5C5C, 0xFFD35C, 0x6CE0FF, 0xB58CFF, 0x7CFF9A, 0xFF9BE0};
        int color = colors[Math.floorMod(seed, colors.length)];
        if (t < 0.8f) {
            dot(out, white, x, y - (0.8f - t) * 2.4f, z, 0.03f, 0xFFE9B0, 1);
        } else if (t < 2.4f) {
            float u = (t - 0.8f) / 1.6f, r = 1.25f * (1 - (1 - u) * (1 - u)), s = 0.045f * (1 - u) + 0.008f;
            for (int i = 0; i < 44; i++) {
                float a = i * 2.39996f, h = 1 - 2 * (i + 0.5f) / 44, q = Mth.sqrt(1 - h * h);
                for (int trail = 0; trail < 2; trail++) {
                    float rr = r * (1 - trail * 0.16f);
                    dot(out, white, x + Mth.cos(a) * q * rr, y + h * rr - u * u * 0.5f, z + Mth.sin(a) * q * rr * 0.4f, s * (1 - trail * 0.4f), trail == 0 ? color : 0xFFFFFF, 1);
                }
            }
        }
    }

    private static float frac(float v) { return v - Mth.floor(v); }

    private static void dot(VertexConsumer out, TextureAtlasSprite s, float x, float y, float z, float r, int rgb, float b) {
        int c = ARGB.color(255, (int) ((rgb >> 16 & 255) * b), (int) ((rgb >> 8 & 255) * b), (int) ((rgb & 255) * b));
        x -= EYE.x; y -= EYE.y; z -= EYE.z;
        out.addVertex(x - r, y - r, z).setColor(c).setUv(s.getU0(), s.getV1()).setLight(LIGHT).setNormal(0, 0, 1);
        out.addVertex(x + r, y - r, z).setColor(c).setUv(s.getU1(), s.getV1()).setLight(LIGHT).setNormal(0, 0, 1);
        out.addVertex(x + r, y + r, z).setColor(c).setUv(s.getU1(), s.getV0()).setLight(LIGHT).setNormal(0, 0, 1);
        out.addVertex(x - r, y + r, z).setColor(c).setUv(s.getU0(), s.getV0()).setLight(LIGHT).setNormal(0, 0, 1);
    }

    private static void sheet(VertexConsumer out, TextureAtlasSprite s, float x0, float y, float z0, float x1, float z1, float h, float b) {
        int c = ARGB.colorFromFloat(1, b, b, b);
        x0 -= EYE.x; x1 -= EYE.x; y -= EYE.y; z0 -= EYE.z; z1 -= EYE.z;
        out.addVertex(x0, y, z0).setColor(c).setUv(s.getU0(), s.getV1()).setLight(LIGHT).setNormal(-1, 0, 0);
        out.addVertex(x1, y, z1).setColor(c).setUv(s.getU1(), s.getV1()).setLight(LIGHT).setNormal(-1, 0, 0);
        out.addVertex(x1, y + h, z1).setColor(c).setUv(s.getU1(), s.getV0()).setLight(LIGHT).setNormal(-1, 0, 0);
        out.addVertex(x0, y + h, z0).setColor(c).setUv(s.getU0(), s.getV0()).setLight(LIGHT).setNormal(-1, 0, 0);
    }

    // ---------------------------------------------------------------- items

    private void items(Minecraft mc, Room room, String hover, float time) {
        float strength = room.daylight.items();
        if (dimLights == null) dimLights = RenderSystem.getDevice().createBuffer(() -> "Stube lights", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, Lighting.UBO_SIZE);
        if (dimmed != strength) {
            dimmed = strength;
            // Shorter light vectors mean less light in the item shader.
            Vector3f a = new Vector3f(0.2f, 1, -0.7f).normalize(strength), b = new Vector3f(-0.2f, 1, 0.7f).normalize(strength);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                RenderSystem.getDevice().createCommandEncoder().writeToBuffer(dimLights.slice(), Std140Builder.onStack(stack, Lighting.UBO_SIZE).putVec3(a).putVec3(b).get());
            }
        }
        RenderSystem.setShaderLights(dimLights.slice());
        items(mc, room, hover, time, false);
        mc.gameRenderer.getLighting().setupFor(Lighting.Entry.LEVEL);
        items(mc, room, hover, time, true);
    }

    private void items(Minecraft mc, Room room, String hover, float time, boolean lit) {
        var dispatcher = mc.gameRenderer.getFeatureRenderDispatcher();
        for (Room.Spot s : room.spots) {
            if (s.prop.id.equals("vitrine") != lit) continue;
            boolean hot = hover.equals(s.trophy.key());
            mc.getItemModelResolver().updateForTopItem(s.state, s.stack, ItemDisplayContext.FIXED, null, null, 0);
            PoseStack pose = at(s.prop);
            pose.translate(s.x, s.y + (hot && s.spins ? 0.03f : 0), s.z);
            float yaw = s.yaw + 180;
            if (s.spins) yaw += hot ? time * 110 : Mth.sin(time * 0.6f + s.x * 5) * 14;
            if (s.trophy == Trophy.JUKEBOX) yaw += time * (de.keckskruemmel.stube.data.Music.on() ? 200 : 25);
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.mulPose(Axis.ZP.rotationDegrees(s.roll));
            float k = s.scale * (hot ? 1.12f : 1);
            pose.scale(k, k, k);
            s.state.submit(pose, dispatcher.getSubmitNodeStorage(), LIGHT, OverlayTexture.NO_OVERLAY, 0);
        }
        dispatcher.renderAllFeatures();
        bufferSource.endBatch();
    }

    // ---------------------------------------------------------------- player, pet, armour, fish

    private void models(Minecraft mc) {
        if (modelSource == mc.getEntityModels() && wide != null) return;
        modelSource = mc.getEntityModels();
        var m = mc.getEntityModels();
        wide = new PlayerModel(m.bakeLayer(ModelLayers.PLAYER), false);
        slim = new PlayerModel(m.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        wolf = new WolfModel(m.bakeLayer(ModelLayers.WOLF));
        fish = new TropicalFishSmallModel(m.bakeLayer(ModelLayers.TROPICAL_FISH_SMALL));
        head = new HumanoidModel<>(m.bakeLayer(ModelLayers.PLAYER_ARMOR.head()));
        chest = new HumanoidModel<>(m.bakeLayer(ModelLayers.PLAYER_ARMOR.chest()));
        legs = new HumanoidModel<>(m.bakeLayer(ModelLayers.PLAYER_ARMOR.legs()));
        feet = new HumanoidModel<>(m.bakeLayer(ModelLayers.PLAYER_ARMOR.feet()));
    }

    private PlayerSkin skin(Minecraft mc, Stage stage) {
        if (stage.visit != null) {
            if (!stage.visit.visiting.equals(visitorName)) {
                visitorName = stage.visit.visiting;
                var lookup = mc.playerSkinRenderCache().createLookup(ResolvableProfile.createUnresolved(visitorName));
                visitorSkin = () -> lookup.get().playerSkin();
            }
            return visitorSkin.get();
        }
        if (ownSkin == null) {
            GameProfile profile = mc.getGameProfile();
            ownSkin = mc.getSkinManager().createLookup(profile, false);
        }
        return ownSkin.get();
    }

    private void figures(Minecraft mc, Room room, RoomRenderState state, float time) {
        float[] t = room.daylight.figure();
        int tint = ARGB.colorFromFloat(1, t[0], t[1], t[2]);
        PlayerSkin skin = skin(mc, state.stage());
        PlayerModel model = skin.model() == PlayerModelType.SLIM ? slim : wide;
        AvatarRenderState a = new AvatarRenderState();
        a.ageInTicks = time * 20;
        Prop sofa = room.byId.get("sofa");
        PoseStack pose = at(sofa);
        boolean asleep = Daylight.sleepTime() && Store.get().light == 0 || SLEEP_PREVIEW;
        if (asleep) {
            // Head on the left armrest, feet to the right, face up
            pose.translate(0.93f, 0.70f + 0.008f * Mth.sin(time * 1.6f), 0.20f);
            pose.mulPose(Axis.ZP.rotationDegrees(90));
            pose.mulPose(Axis.YP.rotationDegrees(90));
            a.xRot = 0;
        } else {
            pose.translate(-0.42f, 0.02f, -0.02f);
            a.isPassenger = true;
            a.yRot = Mth.clamp(state.lookX() * 45 + 24, -60, 70);
            a.xRot = Mth.clamp(state.lookY() * 24 + 4, -25, 28);
        }
        pose.scale(-0.9375f, -0.9375f, 0.9375f);
        pose.translate(0, -1.501f, 0);
        // Models look along -z after the flip, the sofa opens to +z.
        pose.mulPose(Axis.YP.rotationDegrees(180));
        model.setupAnim(a);
        if (!asleep) {
            model.rightArm.xRot = -0.62f; model.leftArm.xRot = -0.62f;
            model.rightArm.zRot = 0.06f; model.leftArm.zRot = -0.06f;
            if (Util.getMillis() < state.stage().waving) {
                model.rightArm.xRot = -2.7f;
                model.rightArm.zRot = 0.25f + 0.35f * Mth.sin(time * 14);
            }
            model.rightLeg.yRot = 0.13f; model.leftLeg.yRot = -0.13f;
        }
        model.renderToBuffer(pose, bufferSource.getBuffer(RenderTypes.entityTranslucent(skin.body().texturePath())), LIGHT, OverlayTexture.NO_OVERLAY, tint);
        bufferSource.endBatch();

        Prop cushion = room.byId.get("cushion");
        if (cushion != null) {
            WolfRenderState w = new WolfRenderState();
            w.isSitting = true;
            w.ageInTicks = time * 20;
            w.tailAngle = (float) (Math.PI / 5) + 0.5f + Mth.sin(time * (Util.getMillis() < state.stage().petted ? 18 : 5)) * 0.12f;
            w.headRollAngle = Mth.sin(time * 0.4f) > 0.9f ? 0.3f : 0;
            w.yRot = Mth.clamp(state.lookX() * 40 - 10, -45, 45);
            w.xRot = Mth.clamp(state.lookY() * 20, -20, 25);
            if (de.keckskruemmel.stube.data.Music.on()) w.xRot += Mth.sin(time * 9) * 9;
            pose = at(cushion);
            pose.translate(0, 0.11f, -0.12f);
            flip(pose);
            wolf.setupAnim(w);
            wolf.renderToBuffer(pose, bufferSource.getBuffer(RenderTypes.entityCutoutNoCull(WOLF)), LIGHT, OverlayTexture.NO_OVERLAY, tint);
            wolf.renderToBuffer(pose, bufferSource.getBuffer(RenderTypes.entityCutoutNoCull(COLLAR)), LIGHT, OverlayTexture.NO_OVERLAY, 0xFFD0342C);
        }
        Prop stand = room.byId.get("armor");
        if (stand != null) {
            HumanoidRenderState h = new HumanoidRenderState();
            pose = at(stand);
            pose.translate(0, 0.07f, 0);
            flip(pose);
            armor(head, h, pose, ARMOR, tint);
            armor(chest, h, pose, ARMOR, tint);
            armor(legs, h, pose, LEGGINGS, tint);
            armor(feet, h, pose, ARMOR, tint);
        }
        Prop tank = room.byId.get("aquarium");
        if (tank != null) {
            int[] colors = {0xFFFF8A2B, 0xFFF4F1E6, 0xFF4AA3FF};
            for (int i = 0; i < 3; i++) {
                float v = time * (0.35f + i * 0.09f) + i * 2.1f, x = Mth.sin(v) * 0.36f, dir = Mth.cos(v);
                pose = at(tank);
                pose.translate(x, 0.72f + i * 0.09f + Mth.sin(time + i * 2) * 0.02f, i * 0.06f);
                pose.mulPose(Axis.YP.rotationDegrees(dir > 0 ? 90 : -90));
                pose.scale(0.42f, 0.42f, 0.42f);
                flip(pose);
                TropicalFishRenderState f = new TropicalFishRenderState();
                f.ageInTicks = time * 20 + i * 9;
                f.isInWater = true;
                fish.setupAnim(f);
                fish.renderToBuffer(pose, bufferSource.getBuffer(RenderTypes.entityCutoutNoCull(FISH)), LIGHT, OverlayTexture.NO_OVERLAY, colors[i]);
            }
        }
        bufferSource.endBatch();
        long happy = state.stage().petted - Util.getMillis();
        if (cushion != null && happy > 0) {
            Vector3f p = new Vector3f();
            for (int i = 0; i < 5; i++) {
                float u = 1 - happy / 1800f + i * 0.13f - 0.3f;
                if (u < 0 || u > 1) continue;
                cushion.toWorld((i - 2) * 0.13f + Mth.sin(u * 6 + i) * 0.04f, 0.95f + u * 0.6f, 0.2f, p);
                text(mc, "\u2764", p.x, p.y, p.z, 0, 0.017f, ARGB.colorFromFloat(Math.min(1, (1 - u) * 2.5f), 1, 0.25f, 0.3f));
            }
        }
        if (asleep) {
            Vector3f p = new Vector3f();
            for (int i = 0; i < 3; i++) {
                float u = frac(time * 0.28f + i / 3f);
                sofa.toWorld(-0.72f + Mth.sin(u * 5) * 0.06f - u * 0.1f, 1.05f + u * 0.75f, 0.2f, p);
                text(mc, "z", p.x, p.y, p.z, 0, 0.012f + u * 0.014f, ARGB.colorFromFloat(Math.min(1, (1 - u) * 2.2f), 1, 1, 1));
            }
        }
    }

    /** Only used by the automated screenshots. */
    public static boolean SLEEP_PREVIEW = false;

    private static void flip(PoseStack pose) {
        pose.scale(-1, -1, 1);
        pose.translate(0, -1.501f, 0);
        pose.mulPose(Axis.YP.rotationDegrees(180));
    }

    private void armor(HumanoidModel<HumanoidRenderState> m, HumanoidRenderState s, PoseStack pose, Identifier texture, int tint) {
        m.setupAnim(s);
        // Arms and chest share one plane, which flickers.
        m.leftArm.zScale = m.rightArm.zScale = 0.985f;
        m.renderToBuffer(pose, bufferSource.getBuffer(RenderTypes.armorCutoutNoCull(texture)), LIGHT, OverlayTexture.NO_OVERLAY, tint);
    }

    // ---------------------------------------------------------------- pictures and text

    private void posters(Minecraft mc, Stage stage, String hover) {
        if (stage.visit != null) return;
        for (int i = 0; i < stage.servers.size(); i++) {
            float[] c = Room.poster(i);
            boolean hot = hover.equals("server:" + i);
            PoseStack pose = camera();
            pose.translate(c[0], c[1], 0.085f + (hot ? 0.02f : 0));
            pose.mulPose(Axis.ZP.rotationDegrees(hot ? 0 : c[2]));
            VertexConsumer paper = bufferSource.getBuffer(RenderTypes.cutoutMovingBlock());
            TextureAtlasSprite w = stage.sprite("block/white_concrete");
            float b = hot ? 1.0f : room(stage);
            rect(paper, pose, w, -0.235f, -0.275f, 0.235f, 0.235f, 0xF5EDDC, b);
            rect2(paper, pose, w, -0.03f, 0.19f, 0.03f, 0.25f, 0xC0392B, b);
            var status = de.keckskruemmel.stube.data.ServerWatch.status(stage.servers.get(i).data.ip);
            int light = switch (status.state()) { case ONLINE -> 0x4CD964; case OFFLINE -> 0xE0453A; default -> 0x9A8D7C; };
            pose.pushPose();
            pose.translate(0, 0, 0.012f);
            rect(paper, pose, w, 0.13f, 0.155f, 0.215f, 0.24f, 0x2A1D13, 1);
            rect(paper, pose, w, 0.147f, 0.172f, 0.198f, 0.223f, 0.002f, light, 1);
            pose.popPose();
            bufferSource.endBatch();
            if (status.state() == de.keckskruemmel.stube.data.ServerWatch.State.ONLINE) {
                String online = String.valueOf(status.online());
                pose.pushPose();
                pose.translate(0.122f, 0.228f, 0.016f);
                pose.scale(0.0078f, -0.0078f, 0.0078f);
                mc.font.drawInBatch(online, -mc.font.width(online), 0, 0xFFFFFFFF, false, pose.last().pose(), bufferSource, Font.DisplayMode.NORMAL, 0xC02A1D13, LIGHT);
                pose.popPose();
                bufferSource.endBatch();
            }
            pose.translate(0, 0.02f, 0.004f);
            picture(pose, stage.servers.get(i).icon.textureLocation(), 0.4f, 0.4f, b, false);
            String name = mc.font.plainSubstrByWidth(net.minecraft.ChatFormatting.stripFormatting(stage.servers.get(i).data.name), 78);
            pose.translate(0, -0.205f, 0.002f);
            pose.scale(0.0056f, -0.0056f, 0.0056f);
            mc.font.drawInBatch(name, -mc.font.width(name) / 2f, 0, 0xFF3A2C20, false, pose.last().pose(), bufferSource, Font.DisplayMode.NORMAL, 0, LIGHT);
        }
        bufferSource.endBatch();
    }

    private void pictures(Stage stage, String hover) {
        if (stage.visit != null) return;
        for (int i = 0; i < Room.FRAMES.length; i++) {
            var f = de.keckskruemmel.stube.data.Pictures.FRAMES[i];
            if (f.texture == null) continue;
            float[] c = Room.FRAMES[i];
            float b = hover.equals("picture:" + i) ? 1.08f : room(stage) + 0.06f, w = c[4], h = c[5];
            PoseStack pose = camera();
            pose.translate(c[0], c[1], c[2]);
            pose.mulPose(Axis.YP.rotationDegrees(c[3]));
            VertexConsumer wood = bufferSource.getBuffer(RenderTypes.cutoutMovingBlock());
            TextureAtlasSprite s = stage.sprite("block/dark_oak_planks"), gold = stage.sprite("block/gold_block");
            rect(wood, pose, s, -w / 2 - 0.05f, -h / 2 - 0.05f, w / 2 + 0.05f, h / 2 + 0.05f, 0xFFFFFF, Math.min(1, b));
            pose.translate(0, 0, 0.004f);
            rect(wood, pose, gold, -w / 2 - 0.012f, -h / 2 - 0.012f, w / 2 + 0.012f, h / 2 + 0.012f, 0xE0C080, Math.min(1, b));
            bufferSource.endBatch();
            pose.translate(0, 0, 0.004f);
            // Fills the frame, whatever shape the screenshot has.
            float du = 0, dv = 0, want = w / h;
            if (f.ratio > want) du = (1 - want / f.ratio) / 2;
            else dv = (1 - f.ratio / want) / 2;
            int color = ARGB.colorFromFloat(1, Math.min(1, b), Math.min(1, b), Math.min(1, b));
            VertexConsumer out = bufferSource.getBuffer(RenderTypes.text(f.texture));
            Matrix4f m = pose.last().pose();
            out.addVertex(m, -w / 2, -h / 2, 0).setColor(color).setUv(du, 1 - dv).setLight(LIGHT);
            out.addVertex(m, w / 2, -h / 2, 0).setColor(color).setUv(1 - du, 1 - dv).setLight(LIGHT);
            out.addVertex(m, w / 2, h / 2, 0).setColor(color).setUv(1 - du, dv).setLight(LIGHT);
            out.addVertex(m, -w / 2, h / 2, 0).setColor(color).setUv(du, dv).setLight(LIGHT);
            bufferSource.endBatch();
        }
    }

    /** Notes rise from the record player while a disc is on. */
    private void notes(Minecraft mc, Room room, float time) {
        Prop box = room.byId.get("jukebox");
        if (box == null || !de.keckskruemmel.stube.data.Music.on()) return;
        int[] colors = {0xFFD98A, 0x8AE0FF, 0xFF9BC4, 0xA8FF9B};
        Vector3f p = new Vector3f();
        for (int i = 0; i < 4; i++) {
            float u = frac(time * 0.42f + i / 4f);
            box.toWorld(Mth.sin(u * 7 + i * 2) * 0.12f, 0.8f + u * 0.75f, 0.1f, p);
            text(mc, i % 2 == 0 ? "\u266A" : "\u266B", p.x, p.y, p.z, 0, 0.018f, (int) (Math.min(1, (1 - u) * 2.5f) * 255) << 24 | colors[i]);
        }
    }

    private static float room(Stage s) { return switch (s.room.daylight) { case DAY -> 0.9f; case EVENING -> 0.74f; case NIGHT -> 0.62f; }; }

    private void picture(PoseStack pose, Identifier texture, float w, float h, float b, boolean frame) {
        if (frame) {
            VertexConsumer out = bufferSource.getBuffer(RenderTypes.cutoutMovingBlock());
            rect(out, pose, Stage.INSTANCE.sprite("block/dark_oak_planks"), -w / 2 - 0.05f, -h / 2 - 0.05f, w / 2 + 0.05f, h / 2 + 0.05f, 0xFFFFFF, b);
            pose.translate(0, 0, 0.006f);
        }
        int c = ARGB.colorFromFloat(1, b, b, b);
        VertexConsumer out = bufferSource.getBuffer(RenderTypes.text(texture));
        Matrix4f m = pose.last().pose();
        out.addVertex(m, -w / 2, -h / 2, 0).setColor(c).setUv(0, 1).setLight(LIGHT);
        out.addVertex(m, w / 2, -h / 2, 0).setColor(c).setUv(1, 1).setLight(LIGHT);
        out.addVertex(m, w / 2, h / 2, 0).setColor(c).setUv(1, 0).setLight(LIGHT);
        out.addVertex(m, -w / 2, h / 2, 0).setColor(c).setUv(0, 0).setLight(LIGHT);
    }

    private static void rect(VertexConsumer out, PoseStack pose, TextureAtlasSprite s, float x0, float y0, float x1, float y1, int rgb, float b) {
        rect(out, pose, s, x0, y0, x1, y1, 0, rgb, b);
    }

    private static void rect2(VertexConsumer out, PoseStack pose, TextureAtlasSprite s, float x0, float y0, float x1, float y1, int rgb, float b) {
        rect(out, pose, s, x0, y0, x1, y1, 0.012f, rgb, b);
    }

    private static void rect(VertexConsumer out, PoseStack pose, TextureAtlasSprite s, float x0, float y0, float x1, float y1, float z, int rgb, float b) {
        Matrix4f m = pose.last().pose();
        int c = ARGB.color(255, (int) ((rgb >> 16 & 255) * b), (int) ((rgb >> 8 & 255) * b), (int) ((rgb & 255) * b));
        out.addVertex(m, x0, y0, z).setColor(c).setUv(s.getU0(), s.getV1()).setLight(LIGHT).setNormal(0, 0, 1);
        out.addVertex(m, x1, y0, z).setColor(c).setUv(s.getU1(), s.getV1()).setLight(LIGHT).setNormal(0, 0, 1);
        out.addVertex(m, x1, y1, z).setColor(c).setUv(s.getU1(), s.getV0()).setLight(LIGHT).setNormal(0, 0, 1);
        out.addVertex(m, x0, y1, z).setColor(c).setUv(s.getU0(), s.getV0()).setLight(LIGHT).setNormal(0, 0, 1);
    }

    private void labels(Minecraft mc, Stage stage, Room room, String hover, float time) {
        if (stage.visit == null) {
            for (int i = 0; i < stage.worlds.size(); i++) {
                float[] c = cell(i);
                String name = net.minecraft.ChatFormatting.stripFormatting(stage.worlds.get(i).summary.getLevelName());
                name = mc.font.plainSubstrByWidth(name, 128);
                float s = Math.min(0.0125f, 0.88f / Math.max(1, mc.font.width(name)));
                text(mc, name, c[0], c[1] - 0.012f, Room.SHELF_DEPTH + 0.016f, 0, s, hover.equals("world:" + i) ? 0xFFFFE08A : 0xFFF1E4CF);
            }
            int next = stage.worlds.size();
            if (stage.worldsLoaded && next < Room.COLS * Room.ROWS) {
                float[] c = cell(next);
                boolean more = stage.worldCount > next, hot = hover.equals("world:" + next);
                text(mc, more ? "..." : "+", c[0], c[1] + 0.42f, 0.4f, 0, 0.04f, hot ? 0xFFFFE08A : 0xFFB9A78E);
            }
        }
        // Question marks where something is still missing
        for (Room.Target t : room.targets) {
            if (t.trophy() == null) continue;
            float[] b = t.box();
            float cx = (b[0] + b[3]) / 2, cy = (b[1] + b[4]) / 2, cz = (b[2] + b[5]) / 2;
            if (!room.view.has(t.trophy())) {
                boolean wall = t.prop().id.equals("wall"), slot = t.prop().id.equals("vitrine");
                if (!wall && !slot) continue;
                Vector3f p = t.prop().toWorld(wall ? 0.08f : cx, cy + (wall ? 0.12f : 0.03f), wall ? cz : 0, new Vector3f());
                text(mc, "?", p.x, p.y, p.z, wall ? 90 : t.prop().place.yaw, wall ? 0.05f : 0.024f, hover.equals(t.id()) ? 0xFFFFE08A : wall ? 0xFF8A7259 : 0xFF8494A8);
            } else if (room.view.isNew(t.trophy())) {
                boolean wall = t.prop().id.equals("wall");
                if (t.trophy() == Trophy.NETHER) cx = 8.33f;
                Vector3f p = t.prop().toWorld(cx, b[4] + 0.12f + 0.03f * Mth.sin(time * 4), cz + (t.prop().id.equals("vitrine") ? 0.4f : 0), new Vector3f());
                text(mc, net.minecraft.client.resources.language.I18n.get("stube.new"), wall ? 0.2f : p.x, p.y, p.z, wall ? 90 : t.prop().movable ? t.prop().place.yaw : 0, wall ? 0.022f : 0.015f, 0xFFFFD84A);
            }
        }
    }

    private void text(Minecraft mc, String s, float x, float y, float z, float yaw, float scale, int color) {
        PoseStack pose = camera();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.scale(scale, -scale, scale);
        mc.font.drawInBatch(s, -mc.font.width(s) / 2f, -4, color, false, pose.last().pose(), bufferSource, Font.DisplayMode.NORMAL, 0, LIGHT);
    }

    /** The player picked a quality, so that is what they get. */
    public static void chosen() { RoomShader.lowered = 0; }

    /** Called with the average frame time. Steps the quality down on weak graphics cards. */
    public static void stuttering() {
        if (RoomShader.lowered >= 4) return;
        RoomShader.lowered++;
        de.keckskruemmel.stube.StubeClient.LOG.info("Menu is slow, lowering room quality to step {}", RoomShader.lowered);
    }

    @Override
    public void close() {
        super.close();
        projection.close();
        SHADER.close();
        if (dimLights != null) dimLights.close();
        dimLights = null;
        dimmed = 0;
    }
}

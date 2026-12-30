package de.keckskruemmel.stube.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.keckskruemmel.stube.StubeClient;
import de.keckskruemmel.stube.data.Store;
import de.keckskruemmel.stube.scene.Daylight;
import de.keckskruemmel.stube.scene.Room;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

import java.util.OptionalInt;

/** The room is drawn into its own targets first. This turns them into the final picture. */
final class RoomShader implements AutoCloseable {
    private static final int UBO = 64 * 2 + 16 * 7;
    private static final RenderPipeline BRIGHT = blur("bright", 0, 0);
    private static final RenderPipeline[] BLUR = {blur("blur_h", 1, 0), blur("blur_v", 0, 1), blur("wide_h", 2.6f, 0), blur("wide_v", 0, 2.6f)};
    private static final RenderPipeline ROOM = quad("room").withFragmentShader(id("core/room")).withSampler("InSampler").withSampler("DepthSampler").withSampler("BloomSampler")
        .withUniform("StubeFx", UniformType.UNIFORM_BUFFER).build();

    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath("stube", path); }

    private static RenderPipeline.Builder quad(String name) {
        return RenderPipeline.builder().withLocation(id("pipeline/" + name)).withVertexShader("core/screenquad")
            .withDepthWrite(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES);
    }

    private static RenderPipeline blur(String name, float x, float y) {
        RenderPipeline.Builder b = quad(name).withFragmentShader(id("core/bloom")).withSampler("InSampler");
        return (x == 0 && y == 0 ? b.withShaderDefine("BRIGHT") : b.withShaderDefine("DIR_X", x).withShaderDefine("DIR_Y", y)).build();
    }

    private static final class Target {
        final GpuTexture texture;
        final GpuTextureView view;
        Target(String name, TextureFormat format, int w, int h) {
            texture = RenderSystem.getDevice().createTexture(() -> "Stube " + name, GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING, format, w, h, 1, 1);
            view = RenderSystem.getDevice().createTextureView(texture);
        }
        void close() { view.close(); texture.close(); }
    }

    private Target color, depth, small, smallB;
    private GpuBuffer uniforms;
    /** Quality steps taken back because the menu stuttered. */
    static int lowered;
    private static boolean broken;

    static int level() {
        int l = Mth.clamp(Store.get().shader, 0, 2);
        return broken ? 0 : lowered >= 4 ? 0 : lowered >= 3 ? Math.min(l, 1) : l;
    }

    /** Redirects drawing into the scene targets. */
    void begin(int outW, int outH) {
        // Twice the size gives smooth edges. Above 1440p the factor shrinks instead of jumping to one.
        double limit = lowered >= 2 ? 1 : lowered == 1 ? 1.5 : 2;
        double f = Mth.clamp(Math.sqrt(14_745_600.0 / ((double) outW * outH)), 1, limit);
        int max = RenderSystem.getDevice().getMaxTextureSize();
        int w = Math.min(max, (int) Math.round(outW * f)), h = Math.min(max, (int) Math.round(outH * f)), sw = Math.max(1, outW / 4), sh = Math.max(1, outH / 4);
        if (color == null || color.texture.getWidth(0) != w || color.texture.getHeight(0) != h) {
            freeTargets();
            color = new Target("colour", TextureFormat.RGBA8, w, h);
            depth = new Target("depth", TextureFormat.DEPTH32, w, h);
            small = new Target("bloom", TextureFormat.RGBA8, sw, sh);
            smallB = new Target("bloom 2", TextureFormat.RGBA8, sw, sh);
        }
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(color.texture, 0xFF0B0806, depth.texture, 1.0);
        RenderSystem.outputColorTextureOverride = color.view;
        RenderSystem.outputDepthTextureOverride = depth.view;
    }

    void finish(GpuTextureView out, Matrix4f projection, Matrix4f view, Vector3f eye, Room room, float time) {
        int level = level();
        if (level > 0 && !(valid(ROOM) && valid(BRIGHT))) {
            StubeClient.LOG.warn("This graphics driver rejects the room shaders, using the plain picture");
            broken = true;
            level = 0;
        }
        if (level == 0) {
            pass(RenderPipelines.TRACY_BLIT, out, color.view, false);
            return;
        }
        pass(BRIGHT, small.view, color.view, false);
        for (int i = 0; i < BLUR.length; i++) pass(BLUR[i], i % 2 == 0 ? smallB.view : small.view, i % 2 == 0 ? small.view : smallB.view, false);
        if (uniforms == null) uniforms = RenderSystem.getDevice().createBuffer(() -> "Stube uniforms", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UBO);
        Matrix4f vp = new Matrix4f(projection).mul(view);
        var setup = room.daylight.setup(room.view);
        var lamp = room.view.furniture.get("lamp");
        float flicker = 0.62f + 0.2f * Mth.sin(time * 7.3f) * Mth.sin(time * 3.1f) + 0.1f * Mth.sin(time * 13.7f);
        float shafts = room.daylight == Daylight.DAY ? 0.62f : room.daylight == Daylight.EVENING ? 0.95f : 0.75f, lamps = room.daylight == Daylight.DAY ? 0.35f : 1;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(uniforms.slice(), Std140Builder.onStack(stack, UBO)
                .putMat4f(vp).putMat4f(new Matrix4f(vp).invert())
                .putVec4(eye.x, eye.y, eye.z, time)
                .putVec4(setup.sunDir()[0], setup.sunDir()[1], setup.sunDir()[2], shafts)
                .putVec4(setup.sun()[0] * 0.4f, setup.sun()[1] * 0.4f, setup.sun()[2] * 0.4f, lamps)
                .putVec4(8.5f, 0.45f, 3.2f, flicker)
                .putVec4(lamp.x, 1.72f, lamp.z, 0)
                .putVec4(3.05f, 3.32f, 4.3f, 0)
                .putVec4(level, room.daylight == Daylight.DAY ? 0.42f : 0.62f, 0, 0).get());
        }
        pass(ROOM, out, color.view, true);
    }

    private static boolean valid(RenderPipeline p) { return RenderSystem.getDevice().precompilePipeline(p).isValid(); }

    private void pass(RenderPipeline pipeline, GpuTextureView out, GpuTextureView in, boolean full) {
        var linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Stube shader", out, OptionalInt.empty())) {
            pass.setPipeline(pipeline);
            pass.bindTexture("InSampler", in, linear);
            if (full) {
                pass.bindTexture("DepthSampler", depth.view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                pass.bindTexture("BloomSampler", small.view, linear);
                pass.setUniform("StubeFx", uniforms);
            }
            pass.draw(0, 3);
        }
    }

    void freeTargets() {
        if (color == null) return;
        color.close(); depth.close(); small.close(); smallB.close();
        color = null;
    }

    @Override
    public void close() {
        freeTargets();
        if (uniforms != null) uniforms.close();
        uniforms = null;
    }
}

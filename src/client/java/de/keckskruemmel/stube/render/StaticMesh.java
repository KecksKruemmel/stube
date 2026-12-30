package de.keckskruemmel.stube.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.Consumer;

/** Block geometry that is uploaded once and then only drawn. */
public final class StaticMesh implements AutoCloseable {
    private final RenderPipeline pipeline;
    private GpuBuffer vertices;
    private int indexCount;

    private StaticMesh(RenderPipeline pipeline) { this.pipeline = pipeline; }

    public static StaticMesh build(boolean translucent, int expectedQuads, Consumer<VertexConsumer> writer) {
        StaticMesh mesh = new StaticMesh(translucent ? RenderPipelines.TRANSLUCENT_MOVING_BLOCK : RenderPipelines.CUTOUT_BLOCK);
        try (ByteBufferBuilder bytes = new ByteBufferBuilder(Math.max(4096, expectedQuads * 4 * DefaultVertexFormat.BLOCK.getVertexSize()))) {
            BufferBuilder builder = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            writer.accept(builder);
            try (MeshData data = builder.build()) {
                if (data != null) {
                    mesh.vertices = RenderSystem.getDevice().createBuffer(() -> "Stube mesh", GpuBuffer.USAGE_VERTEX, data.vertexBuffer());
                    mesh.indexCount = data.drawState().indexCount();
                }
            }
        }
        return mesh;
    }

    public void draw(Matrix4f modelView, float brightness) {
        if (vertices == null) return;
        Minecraft mc = Minecraft.getInstance();
        GpuBufferSlice transform = RenderSystem.getDynamicUniforms()
            .writeTransform(modelView, new Vector4f(brightness, brightness, brightness, 1), new Vector3f(), new Matrix4f());
        RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
        GpuBuffer indexBuffer = indices.getBuffer(indexCount);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Stube mesh",
            RenderSystem.outputColorTextureOverride, OptionalInt.empty(), RenderSystem.outputDepthTextureOverride, OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transform);
            pass.setVertexBuffer(0, vertices);
            pass.bindTexture("Sampler0", mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView(), RenderTypes.MOVING_BLOCK_SAMPLER.get());
            pass.bindTexture("Sampler2", mc.gameRenderer.lightTexture().getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.setIndexBuffer(indexBuffer, indices.type());
            pass.drawIndexed(0, 0, indexCount, 1);
        }
    }

    @Override
    public void close() {
        if (vertices != null) vertices.close();
        vertices = null;
    }
}

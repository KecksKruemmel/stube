package de.keckskruemmel.stube.data;

import com.mojang.blaze3d.vertex.VertexConsumer;
import de.keckskruemmel.stube.StubeClient;
import de.keckskruemmel.stube.render.StaticMesh;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A small cut-out of a world around the player, shown as a model on the shelf. */
public final class WorldSnapshot {
    public static final int SIZE = 17, HEIGHT = 17;
    private static final int BELOW = 3;
    private final BlockState[] blocks;

    /** Lowest layer that holds anything, so the model stands on its board. */
    private final int base;

    private WorldSnapshot(BlockState[] blocks) {
        this.blocks = blocks;
        int i = 0;
        while (i < blocks.length && blocks[i].isAir()) i++;
        base = i == blocks.length ? 0 : i / (SIZE * SIZE);
    }

    public static Path file(String levelId) {
        String safe = levelId.replaceAll("[^A-Za-z0-9._ -]", "_");
        return Store.DIR.resolve("worlds").resolve(safe + "_" + Integer.toHexString(levelId.hashCode()) + ".nbt");
    }

    /** Called when the game is paused in singleplayer, right before most people leave. */
    public static void capture(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.getSingleplayerServer() == null) return;
        String id = mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();
        BlockPos pos = mc.player.blockPosition();
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        Path file = file(id);
        if (!level.dimensionType().hasSkyLight() && Files.exists(file)) return;
        // Down in a cave: keep the last nice picture of the surface instead.
        if (ground > pos.getY() + 6 && level.dimensionType().hasSkyLight() && Files.exists(file)) return;
        int y0 = Math.max(level.getMinY(), Math.min(pos.getY(), ground) - BELOW);
        BlockState[] b = new BlockState[SIZE * SIZE * HEIGHT];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int filled = 0;
        for (int y = 0; y < HEIGHT; y++) for (int z = 0; z < SIZE; z++) for (int x = 0; x < SIZE; x++) {
            p.set(pos.getX() + x - SIZE / 2, y0 + y, pos.getZ() + z - SIZE / 2);
            BlockState s = level.getBlockState(p);
            b[index(x, y, z)] = s;
            if (!s.isAir()) filled++;
        }
        if (filled < 40) return;
        Util.ioPool().execute(() -> save(file, b));
    }

    private static int index(int x, int y, int z) { return (y * SIZE + z) * SIZE + x; }

    private static synchronized void save(Path file, BlockState[] blocks) {
        try {
            Map<BlockState, Integer> palette = new LinkedHashMap<>();
            int[] data = new int[blocks.length];
            for (int i = 0; i < blocks.length; i++) {
                Integer k = palette.get(blocks[i]);
                if (k == null) palette.put(blocks[i], k = palette.size());
                data[i] = k;
            }
            ListTag list = new ListTag();
            palette.keySet().forEach(s -> list.add(NbtUtils.writeBlockState(s)));
            CompoundTag tag = new CompoundTag();
            tag.put("palette", list);
            tag.putIntArray("blocks", data);
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            NbtIo.writeCompressed(tag, tmp);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            StubeClient.LOG.warn("Could not save world model {}", file, e);
        }
    }

    /** Null if there is no model yet. */
    public static WorldSnapshot load(String levelId) {
        Path file = file(levelId);
        if (!Files.isRegularFile(file)) return null;
        try {
            CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.create(16L * 1024 * 1024));
            HolderGetter<Block> lookup = BuiltInRegistries.BLOCK;
            List<BlockState> palette = new ArrayList<>();
            for (var e : tag.getListOrEmpty("palette")) palette.add(e instanceof CompoundTag c ? NbtUtils.readBlockState(lookup, c) : Blocks.AIR.defaultBlockState());
            int[] data = tag.getIntArray("blocks").orElse(new int[0]);
            if (data.length != SIZE * SIZE * HEIGHT) return null;
            BlockState[] b = new BlockState[data.length];
            for (int i = 0; i < b.length; i++) b[i] = data[i] >= 0 && data[i] < palette.size() ? palette.get(data[i]) : Blocks.AIR.defaultBlockState();
            return new WorldSnapshot(b);
        } catch (Exception e) {
            StubeClient.LOG.warn("Could not read world model {}", file, e);
            return null;
        }
    }

    private BlockState at(int x, int y, int z) {
        return x < 0 || y < 0 || z < 0 || x >= SIZE || y >= HEIGHT || z >= SIZE ? Blocks.AIR.defaultBlockState() : blocks[index(x, y, z)];
    }

    private boolean solid(int x, int y, int z) { return at(x, y, z).isSolidRender(); }

    /** Centred on x/z, bottom at y = 0, one unit per block. */
    public StaticMesh mesh() {
        return StaticMesh.build(false, 6000, this::write);
    }

    private void write(VertexConsumer out) {
        Minecraft mc = Minecraft.getInstance();
        TextureAtlas atlas = mc.getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.BLOCKS);
        RandomSource random = RandomSource.create();
        List<BlockModelPart> parts = new ArrayList<>();
        for (int y = 0; y < HEIGHT; y++) for (int z = 0; z < SIZE; z++) for (int x = 0; x < SIZE; x++) {
            BlockState s = at(x, y, z);
            if (s.isAir()) continue;
            boolean any = false;
            if (!s.getFluidState().isEmpty()) {
                boolean lava = s.getFluidState().is(Fluids.LAVA) || s.getFluidState().is(Fluids.FLOWING_LAVA);
                cube(out, atlas.getSprite(Identifier.withDefaultNamespace(lava ? "block/lava_still" : "block/water_still")), lava ? 0xFFFFFF : 0x4C7DE8, x, y, z,
                    at(x, y + 1, z).getFluidState().isEmpty() ? 0.88f : 1, true);
                any = true;
            }
            parts.clear();
            random.setSeed(s.getSeed(new BlockPos(x, y, z)));
            mc.getBlockRenderer().getBlockModel(s).collectParts(random, parts);
            Vec3 offset = s.getOffset(new BlockPos(x, y, z));
            for (BlockModelPart part : parts) {
                for (int d = -1; d < 6; d++) {
                    Direction dir = d < 0 ? null : Direction.values()[d];
                    List<BakedQuad> quads = part.getQuads(dir);
                    any |= !quads.isEmpty();
                    if (dir != null) {
                        BlockState n = at(x + dir.getStepX(), y + dir.getStepY(), z + dir.getStepZ());
                        if (n.isSolidRender() || n == s && s.skipRendering(n, dir)) continue;
                        if (dir == Direction.DOWN && y == base) continue;
                    }
                    for (BakedQuad q : quads) quad(out, q, s, x, y, z, offset);
                }
            }
            // Chests, beds and signs have no block model, so show a block in their map colour.
            if (!any && s.getFluidState().isEmpty()) {
                int col = s.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col;
                if (col != 0) cube(out, atlas.getSprite(Identifier.withDefaultNamespace("block/white_concrete")), col, x, y, z,
                    (float) Math.clamp(s.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).max(Direction.Axis.Y), 0.1, 1), false);
            }
        }
    }

    private void quad(VertexConsumer out, BakedQuad q, BlockState s, int x, int y, int z, Vec3 off) {
        int tint = q.isTinted() ? Minecraft.getInstance().getBlockColors().getColor(s, null, null, q.tintIndex()) : -1;
        for (int i = 0; i < 4; i++) {
            var p = q.position(i);
            float f = q.shade() ? shade(q.direction()) * ao(x + p.x(), y + p.y(), z + p.z(), q.direction()) : 1;
            vertex(out, x + p.x() + (float) off.x, y + p.y(), z + p.z() + (float) off.z, tint, f, UVPair.unpackU(q.packedUV(i)), UVPair.unpackV(q.packedUV(i)), q.direction());
        }
    }

    private static float shade(Direction d) {
        return switch (d) { case UP -> 1f; case DOWN -> 0.5f; case NORTH, SOUTH -> 0.82f; default -> 0.66f; };
    }

    private float ao(float x, float y, float z, Direction d) {
        float cx = x + d.getStepX() * 0.5f, cy = y + d.getStepY() * 0.5f, cz = z + d.getStepZ() * 0.5f;
        int n = 0;
        for (int i = 0; i < 4; i++) {
            float a = (i & 1) == 0 ? -0.4f : 0.4f, b = (i & 2) == 0 ? -0.4f : 0.4f;
            float px = cx, py = cy, pz = cz;
            switch (d.getAxis()) {
                case X -> { py += a; pz += b; }
                case Y -> { px += a; pz += b; }
                default -> { px += a; py += b; }
            }
            if (solid((int) Math.floor(px), (int) Math.floor(py), (int) Math.floor(pz))) n++;
        }
        return 1 - 0.17f * Math.min(n, 3);
    }

    private void cube(VertexConsumer out, TextureAtlasSprite sp, int rgb, int x, int y, int z, float h, boolean fluid) {
        for (Direction d : Direction.values()) {
            BlockState n = at(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ());
            if (d == Direction.DOWN && y == base || n.isSolidRender() || fluid && !n.getFluidState().isEmpty()) continue;
            float[][] c = switch (d) {
                case UP -> new float[][]{{0, h, 1}, {1, h, 1}, {1, h, 0}, {0, h, 0}};
                case DOWN -> new float[][]{{0, 0, 0}, {1, 0, 0}, {1, 0, 1}, {0, 0, 1}};
                case SOUTH -> new float[][]{{0, 0, 1}, {1, 0, 1}, {1, h, 1}, {0, h, 1}};
                case NORTH -> new float[][]{{1, 0, 0}, {0, 0, 0}, {0, h, 0}, {1, h, 0}};
                case EAST -> new float[][]{{1, 0, 1}, {1, 0, 0}, {1, h, 0}, {1, h, 1}};
                case WEST -> new float[][]{{0, 0, 0}, {0, 0, 1}, {0, h, 1}, {0, h, 0}};
            };
            float[] u = {0, 1, 1, 0}, v = {1, 1, 0, 0};
            for (int i = 0; i < 4; i++) vertex(out, x + c[i][0], y + c[i][1], z + c[i][2], rgb, shade(d), sp.getU(u[i]), sp.getV(v[i]), d);
        }
    }

    private void vertex(VertexConsumer out, float x, float y, float z, int rgb, float f, float u, float v, Direction d) {
        out.addVertex(x - SIZE / 2f, y - base, z - SIZE / 2f)
            .setColor((int) ((rgb >> 16 & 255) * f), (int) ((rgb >> 8 & 255) * f), (int) ((rgb & 255) * f), 255)
            .setUv(u, v).setLight(0xF000F0).setNormal(d.getStepX(), d.getStepY(), d.getStepZ());
    }
}

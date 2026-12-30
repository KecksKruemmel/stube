package de.keckskruemmel.stube.data;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import de.keckskruemmel.stube.StubeClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** The framed screenshots on the walls. */
public final class Pictures {
    public static final int SLOTS = 4;
    private static final int MAX = 1280;

    public static final class Frame {
        public Identifier texture;
        public float ratio = 16 / 9f;
        public String file;
        private int request;
    }

    private static final class Photo extends DynamicTexture {
        Photo(NativeImage image) {
            super(() -> "stube picture", image);
            sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }
    }

    public static final Frame[] FRAMES = {new Frame(), new Frame(), new Frame(), new Frame()};
    /** Newest first. */
    public static List<String> files = List.of();

    private Pictures() {}

    private static Path folder() { return Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots"); }

    public static void refresh() {
        Util.ioPool().execute(() -> {
            List<String> found = List.of();
            if (Files.isDirectory(folder())) try (Stream<Path> s = Files.list(folder())) {
                found = s.filter(p -> p.getFileName().toString().endsWith(".png")).map(p -> {
                    try {
                        return new Object[]{p.getFileName().toString(), Files.getLastModifiedTime(p).toMillis(), Files.size(p)};
                    } catch (Exception e) {
                        return new Object[]{"", 0L, 0L};
                    }
                }).filter(o -> (long) o[2] > 0 && (long) o[2] < 60_000_000).sorted((a, b) -> Long.compare((long) b[1], (long) a[1])).map(o -> (String) o[0]).toList();
            } catch (Exception e) {
                StubeClient.LOG.warn("Could not list screenshots", e);
            }
            List<String> done = found;
            Minecraft.getInstance().execute(() -> hang(done));
        });
    }

    /** Chosen pictures keep their place, the other frames show the newest ones. */
    private static void hang(List<String> found) {
        files = found;
        List<String> chosen = Store.get().pictures;
        List<String> free = new java.util.ArrayList<>(found);
        free.removeAll(chosen);
        for (int i = 0; i < SLOTS; i++) {
            String want = i < chosen.size() && found.contains(chosen.get(i)) ? chosen.get(i) : free.isEmpty() ? null : free.removeFirst();
            show(i, want);
        }
    }

    public static void show(int slot, String file) {
        Frame f = FRAMES[slot];
        if (java.util.Objects.equals(f.file, file)) return;
        f.file = file;
        int id = ++f.request;
        if (file == null) {
            drop(slot);
            return;
        }
        Util.ioPool().execute(() -> {
            NativeImage image = null;
            try (InputStream in = Files.newInputStream(folder().resolve(file))) {
                image = NativeImage.read(in);
                float k = Math.min(1, MAX / (float) Math.max(image.getWidth(), image.getHeight()));
                if (k < 1) {
                    NativeImage small = new NativeImage(Math.max(1, Math.round(image.getWidth() * k)), Math.max(1, Math.round(image.getHeight() * k)), false);
                    image.resizeSubRectTo(0, 0, image.getWidth(), image.getHeight(), small);
                    image.close();
                    image = small;
                }
            } catch (Exception e) {
                StubeClient.LOG.debug("Unusable screenshot {}", file, e);
            }
            NativeImage ready = image;
            Minecraft.getInstance().execute(() -> {
                if (id != f.request || ready == null) {
                    if (ready != null) ready.close();
                    if (id == f.request) drop(slot);
                    return;
                }
                drop(slot);
                f.ratio = ready.getWidth() / (float) ready.getHeight();
                Identifier name = Identifier.fromNamespaceAndPath("stube", "picture/" + slot);
                Minecraft.getInstance().getTextureManager().register(name, new Photo(ready));
                f.texture = name;
            });
        });
    }

    private static void drop(int slot) {
        Frame f = FRAMES[slot];
        if (f.texture != null) Minecraft.getInstance().getTextureManager().release(f.texture);
        f.texture = null;
    }

    /** Steps to another picture and leaves it hanging there. */
    public static void step(int slot, int by) {
        if (files.size() < 2) return;
        int at = Math.max(0, files.indexOf(FRAMES[slot].file));
        String next = files.get(Math.floorMod(at + by, files.size()));
        List<String> chosen = Store.get().pictures;
        while (chosen.size() < SLOTS) chosen.add("");
        chosen.set(slot, next);
        Store.get().save();
        show(slot, next);
    }
}

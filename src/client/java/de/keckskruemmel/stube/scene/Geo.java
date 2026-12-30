package de.keckskruemmel.stube.scene;

import java.util.ArrayList;
import java.util.List;

/** Collects textured quads and the boxes that throw shadows, in the local space of one prop. */
public final class Geo {
    public static final int UP = 1, DOWN = 2, NORTH = 4, SOUTH = 8, WEST = 16, EAST = 32, ALL = 63;

    public static final class Quad {
        /** Four corners, counter clockwise seen from the front. */
        public final float[] p = new float[12];
        public final float[] uv = new float[8];
        public float nx, ny, nz;
        public String sprite;
        public int rgb;
        /** 0 = lit by the room, above 0 = glows with this brightness. */
        public float glow;
        public boolean translucent;
    }

    public final List<Quad> quads = new ArrayList<>();
    /** x0 y0 z0 x1 y1 z1 */
    public final List<float[]> occluders = new ArrayList<>();
    public float step = 0.5f;
    private float glow;
    private boolean shadow = true, stretch, translucent;

    public Geo step(float s) { step = s; return this; }
    public Geo glow(float g) { glow = g; return this; }
    public Geo shadow(boolean s) { shadow = s; return this; }
    /** Stretch the texture once over each face instead of tiling it per block. */
    public Geo stretch(boolean s) { stretch = s; return this; }
    public Geo translucent(boolean t) { translucent = t; return this; }

    public Geo box(String sprite, int rgb, double x0, double y0, double z0, double x1, double y1, double z1) {
        return box(sprite, rgb, x0, y0, z0, x1, y1, z1, ALL);
    }

    public Geo box(String sprite, int rgb, double ax, double ay, double az, double bx, double by, double bz, int faces) {
        float x0 = (float) ax, y0 = (float) ay, z0 = (float) az, x1 = (float) bx, y1 = (float) by, z1 = (float) bz;
        if ((faces & UP) != 0) face(sprite, rgb, x0, y1, z1, 1, 0, 0, 0, 0, -1, x1 - x0, z1 - z0, 0, 1, 0, x0, -z1);
        if ((faces & DOWN) != 0) face(sprite, rgb, x0, y0, z0, 1, 0, 0, 0, 0, 1, x1 - x0, z1 - z0, 0, -1, 0, x0, z0);
        if ((faces & SOUTH) != 0) face(sprite, rgb, x0, y0, z1, 1, 0, 0, 0, 1, 0, x1 - x0, y1 - y0, 0, 0, 1, x0, y0);
        if ((faces & NORTH) != 0) face(sprite, rgb, x1, y0, z0, -1, 0, 0, 0, 1, 0, x1 - x0, y1 - y0, 0, 0, -1, -x1, y0);
        if ((faces & EAST) != 0) face(sprite, rgb, x1, y0, z1, 0, 0, -1, 0, 1, 0, z1 - z0, y1 - y0, 1, 0, 0, -z1, y0);
        if ((faces & WEST) != 0) face(sprite, rgb, x0, y0, z0, 0, 0, 1, 0, 1, 0, z1 - z0, y1 - y0, -1, 0, 0, z0, y0);
        if (shadow && glow == 0 && !translucent) occluders.add(new float[]{x0, y0, z0, x1, y1, z1});
        return this;
    }

    /** Origin plus two axes; s0/t0 anchor the texture so neighbouring boxes line up. */
    private void face(String sprite, int rgb, float ox, float oy, float oz, float ux, float uy, float uz, float vx, float vy, float vz,
                      float w, float h, float nx, float ny, float nz, float s0, float t0) {
        if (w <= 1e-4f || h <= 1e-4f) return;
        float[] ss = cuts(s0, w), ts = cuts(t0, h);
        for (int i = 0; i + 1 < ss.length; i++) {
            for (int j = 0; j + 1 < ts.length; j++) {
                float a0 = ss[i], a1 = ss[i + 1], b0 = ts[j], b1 = ts[j + 1];
                Quad q = new Quad();
                q.sprite = sprite;
                q.rgb = rgb;
                q.glow = glow;
                q.translucent = translucent;
                q.nx = nx; q.ny = ny; q.nz = nz;
                float[] a = {a0, a1, a1, a0}, b = {b0, b0, b1, b1};
                float fu = (float) Math.floor((a0 + a1) / 2), fv = (float) Math.floor((b0 + b1) / 2);
                for (int k = 0; k < 4; k++) {
                    float s = a[k] - s0, t = b[k] - t0;
                    q.p[k * 3] = ox + ux * s + vx * t;
                    q.p[k * 3 + 1] = oy + uy * s + vy * t;
                    q.p[k * 3 + 2] = oz + uz * s + vz * t;
                    q.uv[k * 2] = stretch ? s / w : a[k] - fu;
                    q.uv[k * 2 + 1] = 1 - (stretch ? t / h : b[k] - fv);
                }
                quads.add(q);
            }
        }
    }

    private float[] cuts(float start, float length) {
        List<Float> c = new ArrayList<>();
        float end = start + length;
        c.add(start);
        for (float g = (float) (Math.floor(start / step) + 1) * step; g < end - 1e-3f; g += step) if (g > start + 1e-3f) c.add(g);
        c.add(end);
        float[] r = new float[c.size()];
        for (int i = 0; i < r.length; i++) r[i] = c.get(i);
        return r;
    }
}

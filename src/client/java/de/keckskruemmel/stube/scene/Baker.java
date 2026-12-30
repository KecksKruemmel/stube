package de.keckskruemmel.stube.scene;

import org.joml.Vector3f;

import java.util.List;
import java.util.stream.IntStream;

/** Computes light and shadow once per layout, so the room looks lit but costs nothing per frame. */
public final class Baker {
    public record Light(float x, float y, float z, float r, float g, float b, float radius) {}

    public record Setup(float[] ambient, List<Light> lights, float[] sunDir, float[] sun) {}

    private static final int AO_RAYS = 14;
    private static final float[][] HEMI = new float[AO_RAYS][];

    static {
        for (int i = 0; i < AO_RAYS; i++) {
            double u = (i + 0.5) / AO_RAYS, r = Math.sqrt(u), phi = i * 2.399963;
            HEMI[i] = new float[]{(float) (r * Math.cos(phi)), (float) (r * Math.sin(phi)), (float) Math.sqrt(1 - u)};
        }
    }

    private Baker() {}

    /** Local copies, so furniture can be dragged on while an older bake still runs. */
    private record Occ(float x, float z, float c, float s, float[] bounds, float[][] boxes) {
        boolean blocks(float ox, float oy, float oz, float dx, float dy, float dz, float max) {
            float px = ox - x, pz = oz - z;
            float lx = px * c - pz * s, lz = px * s + pz * c, ex = dx * c - dz * s, ez = dx * s + dz * c;
            if (!slab(lx, oy, lz, ex, dy, ez, max, bounds)) return false;
            for (float[] b : boxes) if (slab(lx, oy, lz, ex, dy, ez, max, b)) return true;
            return false;
        }

        private static boolean slab(float ox, float oy, float oz, float dx, float dy, float dz, float max, float[] b) {
            float t0 = 0.012f, t1 = max;
            for (int i = 0; i < 3; i++) {
                float o = i == 0 ? ox : i == 1 ? oy : oz, d = i == 0 ? dx : i == 1 ? dy : dz;
                if (Math.abs(d) < 1e-6f) {
                    if (o <= b[i] || o >= b[i + 3]) return false;
                    continue;
                }
                float inv = 1 / d, a = (b[i] - o) * inv, e = (b[i + 3] - o) * inv;
                t0 = Math.max(t0, Math.min(a, e));
                t1 = Math.min(t1, Math.max(a, e));
                if (t0 >= t1) return false;
            }
            return true;
        }
    }

    public static float[][] bake(List<Prop> props, Setup setup) {
        Occ[] occ = props.stream().filter(p -> !p.geo.occluders.isEmpty()).map(p -> {
            float a = (float) Math.toRadians(p.place.yaw);
            return new Occ(p.place.x, p.place.z, (float) Math.cos(a), (float) Math.sin(a), p.bounds, p.geo.occluders.toArray(new float[0][]));
        }).toArray(Occ[]::new);
        float[][] out = new float[props.size()][];
        for (int i = 0; i < out.length; i++) {
            Prop p = props.get(i);
            float a = (float) Math.toRadians(p.place.yaw), c = (float) Math.cos(a), s = (float) Math.sin(a), px = p.place.x, pz = p.place.z;
            List<Geo.Quad> quads = p.geo.quads;
            float[] col = new float[quads.size() * 12];
            IntStream.range(0, quads.size()).parallel().forEach(qi -> {
                Geo.Quad q = quads.get(qi);
                float cx = (q.p[0] + q.p[6]) / 2, cy = (q.p[1] + q.p[7]) / 2, cz = (q.p[2] + q.p[8]) / 2;
                for (int k = 0; k < 4; k++) {
                    int o = qi * 12 + k * 3;
                    if (q.glow > 0) {
                        col[o] = col[o + 1] = col[o + 2] = q.glow;
                        continue;
                    }
                    // Pull the sample slightly inside the face, otherwise edges touch their neighbours.
                    float lx = q.p[k * 3] + (cx - q.p[k * 3]) * 0.06f, ly = q.p[k * 3 + 1] + (cy - q.p[k * 3 + 1]) * 0.06f, lz = q.p[k * 3 + 2] + (cz - q.p[k * 3 + 2]) * 0.06f;
                    light(occ, setup, px + lx * c + lz * s, ly, pz - lx * s + lz * c, q.nx * c + q.nz * s, q.ny, -q.nx * s + q.nz * c, col, o);
                }
            });
            out[i] = col;
        }
        return out;
    }

    private static boolean blocked(Occ[] occ, float x, float y, float z, float dx, float dy, float dz, float max) {
        for (Occ o : occ) if (o.blocks(x, y, z, dx, dy, dz, max)) return true;
        return false;
    }

    private static void light(Occ[] occ, Setup setup, float x, float y, float z, float nx, float ny, float nz, float[] out, int o) {
        x += nx * 0.01f; y += ny * 0.01f; z += nz * 0.01f;
        Vector3f t = Math.abs(ny) > 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f n = new Vector3f(nx, ny, nz);
        t.cross(n).normalize();
        Vector3f b = new Vector3f(n).cross(t);
        int open = 0;
        for (float[] h : HEMI) {
            float dx = t.x * h[0] + b.x * h[1] + nx * h[2], dy = t.y * h[0] + b.y * h[1] + ny * h[2], dz = t.z * h[0] + b.z * h[1] + nz * h[2];
            if (!blocked(occ, x, y, z, dx, dy, dz, 1.1f)) open++;
        }
        float ao = 0.22f + 0.78f * open / AO_RAYS;
        float hemi = 0.86f + 0.14f * ny;
        float r = setup.ambient[0] * ao * hemi, g = setup.ambient[1] * ao * hemi, bl = setup.ambient[2] * ao * hemi;
        for (Light l : setup.lights) {
            float vis = 0;
            for (int i = 0; i < 4; i++) {
                float jx = (i & 1) == 0 ? -l.radius : l.radius, jz = (i & 2) == 0 ? -l.radius : l.radius;
                float dx = l.x + jx - x, dy = l.y - y, dz = l.z + jz - z;
                float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                float dot = (nx * dx + ny * dy + nz * dz) / d;
                float wrap = Math.max(0, dot * 0.85f + 0.15f);
                if (wrap <= 0 || blocked(occ, x, y, z, dx / d, dy / d, dz / d, d - 0.02f)) continue;
                vis += wrap / (1 + 0.32f * d * d) / 4;
            }
            float soft = vis * (0.6f + 0.4f * ao);
            r += l.r * soft; g += l.g * soft; bl += l.b * soft;
        }
        if (setup.sun != null) {
            float dot = nx * setup.sunDir[0] + ny * setup.sunDir[1] + nz * setup.sunDir[2];
            if (dot > 0) {
                float vis = 0;
                for (int i = 0; i < 4; i++) {
                    float dx = setup.sunDir[0] + ((i & 1) - 0.5f) * 0.05f, dy = setup.sunDir[1] + ((i >> 1) - 0.5f) * 0.05f, dz = setup.sunDir[2];
                    if (!blocked(occ, x, y, z, dx, dy, dz, 30)) vis += dot / 4;
                }
                r += setup.sun[0] * vis; g += setup.sun[1] * vis; bl += setup.sun[2] * vis;
            }
        }
        out[o] = tone(r); out[o + 1] = tone(g); out[o + 2] = tone(bl);
    }

    private static float tone(float v) {
        return (float) Math.pow(1 - Math.exp(-1.55 * v), 0.72);
    }
}

package de.keckskruemmel.stube.scene;

import de.keckskruemmel.stube.data.Store;
import de.keckskruemmel.stube.render.StaticMesh;
import org.joml.Vector3f;

/** One thing in the room: its geometry, where it stands and, if movable, its footprint. */
public final class Prop {
    public final String id;
    public final Geo geo;
    public final boolean movable;
    public final Store.Place place;
    /** Half width, height and half depth, used for picking and for keeping furniture inside the walls. */
    public final float halfW, height, halfD;
    public float[] colors;
    public StaticMesh mesh, glass;
    public float[] bounds;

    public Prop(String id, Geo geo, boolean movable, Store.Place place, float halfW, float height, float halfD) {
        this.id = id;
        this.geo = geo;
        this.movable = movable;
        this.place = place;
        this.halfW = halfW;
        this.height = height;
        this.halfD = halfD;
        float[] b = {1e9f, 1e9f, 1e9f, -1e9f, -1e9f, -1e9f};
        for (float[] o : geo.occluders) for (int i = 0; i < 3; i++) {
            b[i] = Math.min(b[i], o[i]);
            b[i + 3] = Math.max(b[i + 3], o[i + 3]);
        }
        bounds = b;
    }

    public void closeMeshes() {
        if (mesh != null) mesh.close();
        if (glass != null) glass.close();
        mesh = glass = null;
    }

    public Vector3f toWorld(float x, float y, float z, Vector3f out) {
        float a = (float) Math.toRadians(place.yaw), c = (float) Math.cos(a), s = (float) Math.sin(a);
        return out.set(place.x + x * c + z * s, y, place.z - x * s + z * c);
    }

    public Vector3f dirToLocal(Vector3f d, Vector3f out) {
        float a = (float) Math.toRadians(place.yaw), c = (float) Math.cos(a), s = (float) Math.sin(a);
        return out.set(d.x * c - d.z * s, d.y, d.x * s + d.z * c);
    }

    public Vector3f toLocal(Vector3f p, Vector3f out) {
        return dirToLocal(new Vector3f(p.x - place.x, p.y, p.z - place.z), out);
    }

    /** Distance along the ray to a local box, or infinity. */
    public static float hit(Vector3f o, Vector3f d, float x0, float y0, float z0, float x1, float y1, float z1) {
        float tMin = 1e-3f, tMax = Float.POSITIVE_INFINITY;
        for (int i = 0; i < 3; i++) {
            float oo = i == 0 ? o.x : i == 1 ? o.y : o.z, dd = i == 0 ? d.x : i == 1 ? d.y : d.z;
            float lo = i == 0 ? x0 : i == 1 ? y0 : z0, hi = i == 0 ? x1 : i == 1 ? y1 : z1;
            if (Math.abs(dd) < 1e-7f) {
                if (oo < lo || oo > hi) return Float.POSITIVE_INFINITY;
                continue;
            }
            float a = (lo - oo) / dd, b = (hi - oo) / dd;
            if (a > b) { float t = a; a = b; b = t; }
            tMin = Math.max(tMin, a);
            tMax = Math.min(tMax, b);
            if (tMin > tMax) return Float.POSITIVE_INFINITY;
        }
        return tMin;
    }
}

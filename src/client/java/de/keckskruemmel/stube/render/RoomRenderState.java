package de.keckskruemmel.stube.render;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.state.pip.PictureInPictureRenderState;
import org.joml.Matrix4f;

/** The room as one element that fills the whole screen. */
public record RoomRenderState(int x1, int y1, Matrix4f projection, Matrix4f view, Stage stage, String hover, float lookX, float lookY)
    implements PictureInPictureRenderState {
    @Override public int x0() { return 0; }
    @Override public int y0() { return 0; }
    @Override public float scale() { return 1; }
    @Override public ScreenRectangle scissorArea() { return null; }
    @Override public ScreenRectangle bounds() { return new ScreenRectangle(0, 0, x1, y1); }
}

package de.keckskruemmel.stube.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** Flat dark button that lets the room shine through. */
public final class SmallButton extends AbstractButton {
    public static final int CREAM = 0xFFF3E8D6, GOLD = 0xFFFFD98A;
    private final Consumer<SmallButton> action;

    public SmallButton(int x, int y, int w, int h, Component text, Consumer<SmallButton> action) {
        super(x, y, w, h, text);
        this.action = action;
    }

    public static void panel(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        g.fill(x0 + 1, y0, x1 - 1, y0 + 1, color);
        g.fill(x0, y0 + 1, x1, y1 - 1, color);
        g.fill(x0 + 1, y1 - 1, x1 - 1, y1, color);
    }

    @Override
    public void onPress(InputWithModifiers input) { action.accept(this); }

    @Override
    protected void renderContents(GuiGraphics g, int mx, int my, float delta) {
        boolean hot = isHoveredOrFocused() && active;
        panel(g, getX(), getY(), getRight(), getBottom(), hot ? 0xE0503520 : 0xB81B130D);
        if (hot) g.fill(getX() + 1, getBottom() - 1, getRight() - 1, getBottom(), GOLD);
        Font font = Minecraft.getInstance().font;
        String s = font.plainSubstrByWidth(getMessage().getString(), getWidth() - 1);
        g.drawString(font, s, getX() + (getWidth() - font.width(s)) / 2, getY() + (getHeight() - 8) / 2, !active ? 0xFF8A7E70 : hot ? GOLD : CREAM, false);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
}

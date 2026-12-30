package de.keckskruemmel.stube.mixin;

import de.keckskruemmel.stube.screen.Backdrop;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.layouts.LayoutElement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSelectionList.class)
public class AbstractSelectionListMixin {
    @Inject(method = "renderSelection", at = @At("HEAD"), cancellable = true)
    private void stube$selection(GuiGraphics g, @Coerce LayoutElement entry, int color, CallbackInfo ci) {
        if (!Backdrop.active()) return;
        Backdrop.selection(g, entry.getX(), entry.getY(), entry.getX() + entry.getWidth(), entry.getY() + entry.getHeight(), ((AbstractWidget) (Object) this).isFocused());
        ci.cancel();
    }
}

package de.keckskruemmel.stube.mixin;

import de.keckskruemmel.stube.screen.Backdrop;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shows the room where the game would draw its panorama. */
@Mixin(Screen.class)
public class ScreenMixin {
    @Inject(method = "renderPanorama", at = @At("HEAD"), cancellable = true)
    private void stube$room(GuiGraphics g, float delta, CallbackInfo ci) {
        if (!Backdrop.active()) return;
        Backdrop.render((Screen) (Object) this, g);
        ci.cancel();
    }

    /** The room is meant to be seen. The dark column behind the text does the job of the blur. */
    @Inject(method = "renderBlurredBackground", at = @At("HEAD"), cancellable = true)
    private void stube$sharp(GuiGraphics g, CallbackInfo ci) {
        if (Backdrop.active()) ci.cancel();
    }
}

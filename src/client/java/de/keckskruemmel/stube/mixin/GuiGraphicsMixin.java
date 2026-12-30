package de.keckskruemmel.stube.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import de.keckskruemmel.stube.screen.Backdrop;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphics.class)
public class GuiGraphicsMixin {
    @Inject(method = "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", at = @At("HEAD"), cancellable = true)
    private void stube$sprite(RenderPipeline pipeline, Identifier id, int x, int y, int w, int h, int color, CallbackInfo ci) {
        if (Backdrop.sprite((GuiGraphics) (Object) this, id, x, y, w, h)) ci.cancel();
    }

    @Inject(method = "blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V", at = @At("HEAD"), cancellable = true)
    private void stube$texture(RenderPipeline pipeline, Identifier id, int x, int y, float u, float v, int w, int h, int uw, int vh, int tw, int th, int color, CallbackInfo ci) {
        if (Backdrop.texture((GuiGraphics) (Object) this, id, x, y, x + w, y + h)) ci.cancel();
    }
}

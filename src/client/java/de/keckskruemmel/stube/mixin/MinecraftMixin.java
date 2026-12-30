package de.keckskruemmel.stube.mixin;

import de.keckskruemmel.stube.StubeClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Minecraft.class)
public class MinecraftMixin {
    /** Every route back to the title screen ends in the room instead. */
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen stube$swapTitleScreen(Screen screen) {
        return StubeClient.replaceTitleScreen(screen);
    }
}

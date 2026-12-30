package de.keckskruemmel.stube;

import de.keckskruemmel.stube.data.Music;
import de.keckskruemmel.stube.data.Store;
import de.keckskruemmel.stube.data.WorldSnapshot;
import de.keckskruemmel.stube.render.RoomRenderer;
import de.keckskruemmel.stube.screen.RoomScreen;
import de.keckskruemmel.stube.screen.SmallButton;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.SpecialGuiElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class StubeClient implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("Stube");
    private int ticks;

    @Override
    public void onInitializeClient() {
        SpecialGuiElementRegistry.register(ctx -> new RoomRenderer(ctx.vertexConsumers()));

        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (screen instanceof PauseScreen) WorldSnapshot.capture(mc);
            // The way back into the room from the classic menu
            if (screen.getClass() == TitleScreen.class && !Store.get().enabled) {
                Screens.getButtons(screen).add(new SmallButton(w - 74, 6, 68, 18, Component.translatable("stube.open"), b -> {
                    Store.get().enabled = true;
                    Store.get().save();
                    mc.setScreen(new RoomScreen());
                }));
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> Util.ioPool().execute(Store.get()::save));
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> Store.get().save());

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            Music.tick(mc);
            if (mc.level != null) RoomRenderer.release();
            if (mc.level == null || mc.getSingleplayerServer() != null) return;
            if (++ticks % 20 == 0) Store.get().multiplayerSeconds++;
            if (ticks % 6000 == 0) Util.ioPool().execute(Store.get()::save);
        });
    }

    public static Screen replaceTitleScreen(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        // Without a world, "no screen" also means the title screen.
        boolean title = screen == null ? mc.level == null : screen.getClass() == TitleScreen.class;
        return title && Store.get().enabled && !mc.isDemo() ? new RoomScreen() : screen;
    }
}

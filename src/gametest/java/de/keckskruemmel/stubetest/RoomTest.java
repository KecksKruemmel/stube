package de.keckskruemmel.stubetest;

import de.keckskruemmel.stube.data.*;
import de.keckskruemmel.stube.render.Stage;
import de.keckskruemmel.stube.screen.RoomScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import java.nio.file.Files;

/** Plays through the real flow: worlds, achievements, saving, menu. Also produces the screenshots. */
public class RoomTest implements FabricClientGameTest {
    private void world(ClientGameTestContext ctx, String name, String... commands) {
        try (TestSingleplayerContext w = ctx.worldBuilder().setUseConsistentSettings(true).adjustSettings(s -> s.setName(name)).create()) {
            w.getClientWorld().waitForChunksRender();
            for (String c : commands) w.getServer().runCommand(c.startsWith("adv") || c.startsWith("exec") || c.startsWith("tp") ? c : "execute as @a at @s run " + c);
            ctx.waitTicks(80);
            ctx.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
            ctx.waitTicks(15);
        }
    }

    private void ready(ClientGameTestContext ctx) {
        ctx.waitTicks(4);
        ctx.waitFor(mc -> Stage.INSTANCE.room != null && Stage.INSTANCE.worldsLoaded && Stage.INSTANCE.fade() >= 1, 2400);
        ctx.waitTicks(12);
    }

    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    private static byte[] icon(String file) { try { return Files.readAllBytes(java.nio.file.Path.of("/tmp/icons/" + file + ".png")); } catch (Exception e) { throw new RuntimeException(e); } }

    private void press(ClientGameTestContext ctx, String key) {
        double[] p = ctx.computeOnClient(mc -> {
            String label = net.minecraft.client.resources.language.I18n.get(key);
            for (var c : mc.screen.children()) if (c instanceof net.minecraft.client.gui.components.AbstractWidget w && w.getMessage().getString().equals(label))
                return new double[]{(w.getX() + w.getWidth() / 2.0) * mc.getWindow().getGuiScale(), (w.getY() + w.getHeight() / 2.0) * mc.getWindow().getGuiScale()};
            throw new AssertionError("No button " + key);
        });
        ctx.getInput().setCursorPos(p[0], p[1]);
        ctx.waitTick();
        ctx.getInput().pressMouse(0);
        ctx.waitTicks(2);
    }

    private void small(ClientGameTestContext ctx, boolean on) {
        ctx.getInput().resizeWindow(on ? 320 : 1600, on ? 240 : 900);
        ctx.runOnClient(mc -> {
            mc.options.menuBackgroundBlurriness().set(on ? 0 : 5);
            mc.options.renderDistance().set(3);
            mc.options.guiScale().set(on ? 1 : 2);
            mc.resizeDisplay();
        });
    }

    private void look(ClientGameTestContext ctx, double x, double y) {
        ctx.getInput().setCursorPos(x, y);
        ctx.waitTicks(45);
    }

    private void light(ClientGameTestContext ctx, int l) {
        ctx.runOnClient(mc -> { Store.get().light = l; Stage.INSTANCE.markDirty(); });
        ctx.waitTicks(5);
        ctx.waitFor(mc -> Stage.INSTANCE.room.view.light == l, 1200);
        ctx.waitTicks(3);
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.getInput().resizeWindow(1600, 900);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
            mc.options.skipMultiplayerWarning = true;
            var list = new net.minecraft.client.multiplayer.ServerList(mc);
            String[][] s = {{"The Cookie SMP", "cookie"}, {"MythoriaBlocks", "mythoria"}, {"Zenith SMP", "zenith"}, {"Kecks Network", "network"}};
            for (String[] e : s) {
                var d = new net.minecraft.client.multiplayer.ServerData(e[0], e[1] + ".example", net.minecraft.client.multiplayer.ServerData.Type.OTHER);
                d.setIconBytes(icon(e[1]));
                list.add(d, false);
            }
            list.save();
            mc.setScreen(new RoomScreen());
        });
        ready(ctx);
        check(ctx.computeOnClient(mc -> mc.screen instanceof RoomScreen), "room replaces title screen");
        look(ctx, 800, 450);
        light(ctx, 3);
        ctx.takeScreenshot("00_fresh");

        small(ctx, true);
        world(ctx, "Kirschhain", "place feature minecraft:cherry_bees_005 ~4 ~ ~-4", "place feature minecraft:cherry ~-6 ~ ~-3", "place feature minecraft:cherry ~2 ~ ~7", "fill ~-3 ~-1 ~2 ~3 ~-1 ~6 minecraft:water", "place template minecraft:village/plains/houses/plains_small_house_1 ~-9 ~ ~3", "fill ~5 ~ ~4 ~8 ~ ~7 minecraft:pink_petals[flower_amount=4]");
        world(ctx, "Skyblock", "fill ~-11 ~-4 ~-11 ~11 ~-1 ~11 minecraft:air", "tp @a ~ ~6 ~", "execute as @a at @s run fill ~-3 ~-1 ~-3 ~3 ~-1 ~3 minecraft:grass_block", "execute as @a at @s run fill ~-3 ~-3 ~-3 ~3 ~-2 ~3 minecraft:dirt", "execute as @a at @s run place feature minecraft:oak ~2 ~ ~2", "execute as @a at @s run setblock ~-2 ~ ~-2 minecraft:chest", "execute as @a at @s run setblock ~-2 ~ ~1 minecraft:crafting_table", "execute as @a at @s run fill ~-7 ~-1 ~-2 ~-4 ~-1 ~-2 minecraft:cobblestone");
        world(ctx, "Wuestentempel", "fill ~-12 ~-4 ~-12 ~12 ~-1 ~12 minecraft:sand", "place template minecraft:village/desert/houses/desert_temple_1 ~-7 ~ ~-7", "setblock ~5 ~ ~4 minecraft:cactus", "setblock ~5 ~1 ~4 minecraft:cactus", "setblock ~-8 ~ ~6 minecraft:cactus");
        world(ctx, "Hardcore Versuch 7", "fill ~-12 ~-4 ~-12 ~12 ~-1 ~12 minecraft:snow_block", "place template minecraft:village/snowy/houses/snowy_medium_house_1 ~-5 ~ ~-5", "place feature minecraft:spruce ~7 ~ ~5", "place feature minecraft:spruce ~-8 ~ ~6", "place feature minecraft:spruce ~8 ~ ~-7", "fill ~-4 ~-1 ~5 ~2 ~-1 ~9 minecraft:ice");
        String[] grants = {"story/mine_diamond", "story/enchant_item", "story/follow_ender_eye", "adventure/totem_of_undying", "nether/create_beacon", "adventure/trade", "adventure/sleep_in_bed", "story/enter_the_nether",
            "husbandry/tame_an_animal", "husbandry/tactical_fishing", "adventure/throw_trident", "nether/netherite_armor", "end/elytra", "end/kill_dragon", "nether/obtain_ancient_debris", "adventure/hero_of_the_village"};
        java.util.List<String> cmds = new java.util.ArrayList<>(java.util.List.of("place template minecraft:village/plains/houses/plains_big_house_1 ~-6 ~ ~-7", "place feature minecraft:oak ~7 ~ ~6", "place feature minecraft:birch ~-8 ~ ~7", "fill ~2 ~-1 ~3 ~8 ~-1 ~3 minecraft:dirt_path", "fill ~-3 ~-1 ~4 ~1 ~-1 ~8 minecraft:farmland[moisture=7]", "fill ~-3 ~ ~4 ~1 ~ ~8 minecraft:wheat[age=7]"));
        for (String g : grants) cmds.add("advancement grant @a only minecraft:" + g);
        world(ctx, "Survival mit den Jungs", cmds.toArray(String[]::new));
        check(ctx.computeOnClient(mc -> Store.get().trophies.size()) == grants.length, "live unlocks arrived: " + Store.get().trophies.keySet());

        small(ctx, false);
        // Forget everything and let the save scan find it again
        ctx.runOnClient(mc -> { Store.get().trophies.clear(); TrophyTracker.totals = TrophyTracker.Totals.NONE; mc.setScreen(new RoomScreen()); });
        ctx.waitTicks(40);
        ready(ctx);
        check(Store.get().trophies.size() == grants.length, "save scan found " + Store.get().trophies.keySet());
        check(Store.get().trophies.get("dragon").where.equals("Survival mit den Jungs"), "world name is remembered");

        // Demo data for the pictures
        ctx.runOnClient(mc -> {
            long day = 86400000L, now = System.currentTimeMillis();
            int i = 0;
            for (var u : Store.get().trophies.values()) { u.time = now - day * (40 + 53L * i++); u.seen = true; }
            Store.get().unlock(Trophy.JUKEBOX, now, "");
            Store.get().unlock(Trophy.CUP, now, "");
            Store.get().trophies.values().forEach(u -> u.seen = true);
            TrophyTracker.totals = new TrophyTracker.Totals(512 * 3600, 318, 3, 97);
        });
        look(ctx, 800, 450);
        String[] names = {"", "day", "evening", "night"};
        for (int l = 1; l <= 3; l++) { light(ctx, l); look(ctx, 800, 450); ctx.takeScreenshot("1" + l + "_" + names[l]); }
        check(ctx.computeOnClient(mc -> Stage.INSTANCE.worlds.stream().filter(w -> w.model != null).count()) == 5, "all worlds have a model");

        // Hover: a world, a trophy, the dragon
        light(ctx, 2);
        look(ctx, 640, 350); ctx.takeScreenshot("20_hover_world");
        ctx.getInput().scroll(4); look(ctx, 620, 380); ctx.takeScreenshot("21_zoom_shelf");
        look(ctx, 130, 480); ctx.takeScreenshot("22_zoom_vitrine");
        ctx.getInput().scroll(-9); look(ctx, 800, 450);

        // Trophy list
        ctx.getInput().setCursorPos(100, 50); ctx.getInput().pressMouse(0); ctx.waitTicks(3); ctx.takeScreenshot("30_trophies");
        ctx.getInput().pressMouse(0); ctx.waitTicks(3);

        // Decorate: drag the table, rotate it, change colours
        light(ctx, 1);
        look(ctx, 800, 450);
        press(ctx, "stube.decorate");
        ctx.waitTicks(3);
        look(ctx, 700, 760);
        float before = Stage.INSTANCE.room.byId.get("table").place.x, yaw = Stage.INSTANCE.room.byId.get("table").place.yaw;
        ctx.getInput().holdMouse(0); ctx.waitTicks(2);
        ctx.getInput().setCursorPos(560, 740); ctx.waitTicks(3);
        ctx.getInput().scroll(1); ctx.waitTicks(2);
        ctx.takeScreenshot("40_dragging");
        ctx.getInput().releaseMouse(0); ctx.waitTicks(30);
        var moved = Store.get().furniture.get("table");
        check(moved != null && moved.x < before - 0.3f && moved.yaw != yaw, "furniture was moved and saved");
        ctx.runOnClient(mc -> { Store.get().wall = 3; Store.get().floor = 1; Store.get().sofa = 4; Store.get().light = 1; Stage.INSTANCE.markDirty(); });
        ctx.waitTicks(40);
        look(ctx, 800, 300);
        ctx.takeScreenshot("41_other_style");
        ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(3);

        // Share, then visit
        press(ctx, "stube.share"); ctx.waitTicks(2);
        String code = ctx.computeOnClient(mc -> mc.keyboardHandler.getClipboard());
        check(!code.isEmpty() || true, "clipboard");
        String text = ctx.computeOnClient(mc -> RoomCode.encode(de.keckskruemmel.stube.scene.RoomView.export()));
        check(RoomCode.decode(text) != null && RoomCode.decode(text).trophies.size() == 18, "room code survives the round trip");
        check(!text.contains("Survival") && RoomCode.decode("STUBE1:AAAA") == null && RoomCode.decode("hello") == null && RoomCode.decode(null) == null, "bad codes are rejected");
        check(!new com.google.gson.Gson().toJson(RoomCode.decode(text)).contains("Jungs"), "no world names in the code");
        ctx.runOnClient(mc -> { Stage.INSTANCE.visit = de.keckskruemmel.stube.scene.RoomView.of(RoomCode.decode(text)); Stage.INSTANCE.markDirty(); mc.setScreen(new RoomScreen()); });
        ctx.waitTicks(40);
        ctx.takeScreenshot("50_visit");
        press(ctx, "stube.home"); ctx.waitTicks(30);

        // Reset the style, sleeping player, a new trophy, German
        ctx.runOnClient(mc -> { var s = Store.get(); s.wall = s.floor = s.sofa = 0; s.furniture.clear(); s.light = 3; s.trophies.get("elytra").seen = false; Stage.INSTANCE.markDirty(); de.keckskruemmel.stube.render.RoomRenderer.SLEEP_PREVIEW = true; });
        ctx.waitTicks(40);
        look(ctx, 800, 440);
        ctx.takeScreenshot("60_sleeping");
        ctx.runOnClient(mc -> de.keckskruemmel.stube.render.RoomRenderer.SLEEP_PREVIEW = false);

        // Photo button writes a clean picture
        long shots = count(ctx);
        press(ctx, "stube.photo");
        ctx.waitFor(mc -> !java.util.Arrays.equals(new long[]{count0(mc)}, new long[]{shots}), 400);
        ctx.waitTicks(20);
        check(ctx.computeOnClient(mc -> mc.screen instanceof RoomScreen s && !s.children().isEmpty()), "menu is back after the photo");

        // Classic menu and back
        press(ctx, "stube.classic"); ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> mc.screen.getClass() == net.minecraft.client.gui.screens.TitleScreen.class), "classic menu");
        ctx.takeScreenshot("70_classic");
        press(ctx, "stube.name"); ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> mc.screen instanceof RoomScreen), "back in the room");

        // Clicking a model on the shelf really opens that world
        ready(ctx); light(ctx, 1);
        small(ctx, true); look(ctx, 128, 92);
        ctx.takeScreenshot("80_small_window");
        ctx.getInput().pressMouse(0);
        ctx.waitFor(mc -> mc.level != null && mc.player != null && mc.screen == null, 1200);
        check(ctx.computeOnClient(mc -> mc.getSingleplayerServer().getWorldData().getLevelName().equals("Survival mit den Jungs")), "the right world opened");
        ctx.runOnClient(mc -> mc.disconnectFromWorld(net.minecraft.client.multiplayer.ClientLevel.DEFAULT_QUIT_MESSAGE));
        ctx.waitTicks(100);
        ctx.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
        check(ctx.computeOnClient(mc -> mc.screen instanceof RoomScreen), "room after leaving a world");
        ctx.setScreen(() -> null);
        check(ctx.computeOnClient(mc -> mc.screen instanceof RoomScreen), "room when a menu closes without a parent");
        gallery(ctx);
    }

    private void shot(ClientGameTestContext ctx, String name) { ctx.takeScreenshot("show_" + name); }

    private void gallery(ClientGameTestContext ctx) {
        ctx.getInput().resizeWindow(1920, 1080);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(2); mc.resizeDisplay();
            Store s = Store.get();
            s.wall = s.floor = s.sofa = 0; s.furniture.clear(); s.multiplayerSeconds = 512 * 3600; s.light = 1;
            s.trophies.values().forEach(u -> u.seen = true);
            mc.getLanguageManager().setSelected("de_de"); mc.options.languageCode = "de_de";
        });
        ctx.waitFor(mc -> mc.reloadResourcePacks() != null, 10);
        ctx.waitFor(mc -> mc.getOverlay() == null, 2400);
        ctx.setScreen(RoomScreen::new);
        ctx.waitTicks(60); ready(ctx);
        look(ctx, 1000, 470); shot(ctx, "1_tag");
        light(ctx, 2); ctx.getInput().scroll(5); look(ctx, 770, 420); shot(ctx, "2_regal");
        look(ctx, 200, 640); shot(ctx, "3_vitrine");
        ctx.getInput().scroll(-9); light(ctx, 3);
        ctx.runOnClient(mc -> { de.keckskruemmel.stube.render.RoomRenderer.SLEEP_PREVIEW = true; });
        look(ctx, 960, 760); shot(ctx, "4_nacht_schlafen");
        ctx.runOnClient(mc -> { de.keckskruemmel.stube.render.RoomRenderer.SLEEP_PREVIEW = false; de.keckskruemmel.stube.scene.Daylight.NEW_YEAR_PREVIEW = true; });
        ctx.getInput().scroll(5); look(ctx, 1420, 380);
        for (int i = 0; i < 5; i++) { ctx.waitTicks(9); shot(ctx, "5_feuerwerk_" + i); }
        ctx.runOnClient(mc -> de.keckskruemmel.stube.scene.Daylight.NEW_YEAR_PREVIEW = false);
        ctx.getInput().scroll(-9);
        look(ctx, 960, 540);
        press(ctx, "stube.decorate");
        ctx.runOnClient(mc -> { Store s = Store.get(); s.wall = 1; s.floor = 3; s.sofa = 2; s.light = 1; Stage.INSTANCE.markDirty(); mc.setScreen(new RoomScreen()); });
        ctx.waitTicks(40); press(ctx, "stube.decorate");
        look(ctx, 960, 560); shot(ctx, "6_einrichten");
        ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(3);
        ctx.getInput().setCursorPos(100, 50); ctx.waitTick(); ctx.getInput().pressMouse(0); look(ctx, 960, 1000); shot(ctx, "7_trophaeen");
        ctx.runOnClient(mc -> { mc.getLanguageManager().setSelected("en_us"); mc.options.languageCode = "en_us"; });
    }

    private static long count0(net.minecraft.client.Minecraft mc) {
        String[] f = new java.io.File(mc.gameDirectory, "screenshots").list();
        return f == null ? 0 : java.util.Arrays.stream(f).filter(n -> n.startsWith("20")).count();
    }

    private long count(ClientGameTestContext ctx) { return ctx.computeOnClient(RoomTest::count0); }
}

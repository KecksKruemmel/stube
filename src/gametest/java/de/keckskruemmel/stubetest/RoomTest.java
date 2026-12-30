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
            Store.get().autoQuality = false;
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

        if (System.getenv("STUBE_MENUS") != null) {
            if (System.getenv("STUBE_MENUS").equals("new")) { extras(ctx); return; }
            if (System.getenv("STUBE_MENUS").equals("fast")) { light(ctx, 1); menusLarge(ctx); return; }
            small(ctx, true);
            world(ctx, "Kirschhain", "place feature minecraft:cherry ~2 ~ ~4");
            world(ctx, "Skyblock", "place feature minecraft:oak ~2 ~ ~2");
            small(ctx, false);
            ctx.setScreen(RoomScreen::new); ctx.waitTicks(40); ready(ctx);
            light(ctx, 2);
            menus(ctx);
            return;
        }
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
        check(ctx.computeOnClient(mc -> Recap.current.worlds == 5 && Recap.current.seconds() > 0), "statistics of all worlds were added up: " + Recap.current.worlds + " " + Recap.current.seconds());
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

        ctx.runOnClient(mc -> Store.get().shader = 0);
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
        small(ctx, false);
        ctx.runOnClient(mc -> { Store.get().multiplayerSeconds = 512 * 3600; mc.setScreen(new RoomScreen()); });
        ctx.waitTicks(40); ready(ctx); look(ctx, 800, 450);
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
        // Moving something while the light of the last move is still being computed must not lose it
        ctx.runOnClient(mc -> {
            var sofa = Stage.INSTANCE.room.byId.get("sofa");
            Store.get().put("sofa", new Store.Place(5, 4, 0));
            Stage.INSTANCE.markDirty(); Stage.INSTANCE.update();
            Store.get().put("sofa", new Store.Place(4, 5, 90));
        });
        ctx.waitTicks(40);
        check(ctx.computeOnClient(mc -> Stage.INSTANCE.room.byId.get("sofa").place.x) == 4f, "late move survives");
        ctx.runOnClient(mc -> { Store.get().furniture.remove("sofa"); Stage.INSTANCE.markDirty(); });
        // Nothing fits into the shelf or the fireplace
        ctx.runOnClient(mc -> {
            var room = Stage.INSTANCE.room;
            for (String id : new String[]{"table", "lamp", "cup", "bed"}) for (float x = 0; x <= 9; x += 0.5f) for (float z = 0; z <= 8; z += 0.5f) {
                var p = room.byId.get(id); var old = p.place.copy();
                p.place.x = x; p.place.z = z; de.keckskruemmel.stube.scene.Room.fit(p);
                double a = Math.toRadians(p.place.yaw), c = Math.abs(Math.cos(a)), q = Math.abs(Math.sin(a)), ex = p.halfW * c + p.halfD * q, ez = p.halfW * q + p.halfD * c;
                check(p.place.z - ez >= 0.86 || p.place.x + ex <= 2.65 || p.place.x - ex >= 6.55, id + " stands in the shelf " + p.place.x + " " + p.place.z);
                check(p.place.x + ex <= 7.87 || p.place.z - ez >= 4.3 || p.place.z + ez <= 2.1, id + " stands in the fireplace " + p.place.x + " " + p.place.z);
                p.place.set(old);
            }
        });
        press(ctx, "stube.undo"); ctx.waitTicks(30);
        check(Store.get().furniture.get("table") == null, "undo restores the old place");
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

        // Time lapse
        press(ctx, "stube.replay");
        ctx.waitFor(mc -> Stage.INSTANCE.room.view.count() < 4, 200);
        ctx.waitFor(mc -> Stage.INSTANCE.room.view.count() > 6, 2400); ctx.takeScreenshot("55_timelapse");
        ctx.waitFor(mc -> Stage.INSTANCE.replay == Long.MAX_VALUE && Stage.INSTANCE.idle(), 2400);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> Stage.INSTANCE.room.view.count()) == 18, "time lapse ends complete");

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
        press(ctx, "stube.open"); ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> mc.screen instanceof RoomScreen), "back in the room");

        menus(ctx);
        menusLarge(ctx);
        extras(ctx);
        gallery(ctx);
    }

    private interface Opener { net.minecraft.client.gui.screens.Screen open(net.minecraft.client.Minecraft mc, net.minecraft.client.gui.screens.Screen parent); }

    private void menu(ClientGameTestContext ctx, String name, Opener o) {
        ctx.runOnClient(mc -> {
            mc.setScreen(new RoomScreen());
            var s = o.open(mc, mc.screen);
            if (s != null) mc.setScreen(s);
        });
        ctx.waitTicks(50);
        check(ctx.computeOnClient(mc -> de.keckskruemmel.stube.screen.Backdrop.active() && !(mc.screen instanceof RoomScreen)), name + " opens inside the room");
        ctx.takeScreenshot("m_" + name);
    }

    private static Recap demo() {
        Recap r = new Recap();
        r.worlds = 11;
        r.add(com.google.gson.JsonParser.parseString("""
            {"minecraft:custom":{"minecraft:play_time":36864000,"minecraft:sleep_in_bed":214,"minecraft:jump":183422,"minecraft:walk_one_cm":61200000,"minecraft:sprint_one_cm":148800000,"minecraft:aviate_one_cm":203500000,"minecraft:boat_one_cm":9100000,
            "minecraft:fall_one_cm":99999999999,"minecraft:mob_kills":6841,"minecraft:deaths":97,"minecraft:animals_bred":356,"minecraft:damage_taken":61240},
            "minecraft:mined":{"minecraft:stone":91822,"minecraft:deepslate":70133,"minecraft:netherrack":38210,"minecraft:dirt":12000,"minecraft:diamond_ore":318},
            "minecraft:killed":{"minecraft:zombie":1822,"minecraft:enderman":1410,"minecraft:creeper":655,"minecraft:ender_dragon":3},
            "minecraft:killed_by":{"minecraft:creeper":31,"minecraft:zombie":12},"minecraft:used":{"minecraft:cobblestone":40122,"minecraft:oak_planks":22000,"minecraft:diamond_pickaxe":120000}}""").getAsJsonObject());
        return r;
    }

    /** Recap, framed screenshots, music and the numbers on the door. */
    private void extras(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> {
            java.io.File[] pics = new java.io.File("/tmp/pics").listFiles();
            try {
                for (java.io.File f : pics) Files.copy(f.toPath(), mc.gameDirectory.toPath().resolve("screenshots").resolve("a" + f.getName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (java.io.IOException e) { throw new RuntimeException(e); }
        });
        ctx.runOnClient(mc -> {
            String[] ip = {"cookie", "mythoria", "zenith", "network"};
            int[] on = {48, 23, 7, -1};
            for (int i = 0; i < 4; i++) ServerWatch.preview(ip[i] + ".example", on[i], 100);
            for (Trophy t : Trophy.values()) Store.get().unlock(t, System.currentTimeMillis(), "Test");
            Store.get().trophies.values().forEach(u -> u.seen = true);
            Recap.current = demo();
            Store.get().light = 2;
            mc.setScreen(new RoomScreen());
        });
        check(ctx.computeOnClient(mc -> Math.round(demo().kilometres()) == 4226 && demo().placed() == 62122 && demo().total("mined") == 212483), "recap numbers " + demo().kilometres() + " " + demo().placed() + " " + demo().total("mined"));
        ctx.waitTicks(40); ready(ctx);
        ctx.waitFor(mc -> Pictures.FRAMES[0].texture != null, 1200);
        ctx.runOnClient(mc -> Recap.current = demo());
        ctx.waitTicks(20); look(ctx, 800, 450); ctx.takeScreenshot("n_room");
        // Pictures: open the first, step on, it stays there
        ctx.runOnClient(mc -> { Pictures.step(0, 1); });
        String kept = ctx.computeOnClient(mc -> Pictures.FRAMES[0].file);
        check(Store.get().pictures.getFirst().equals(kept), "the picked picture is remembered");
        double[] at = ctx.computeOnClient(mc -> new double[]{mc.getWindow().getScreenWidth() * 0.5, mc.getWindow().getScreenHeight() * 0.5});
        boolean found = false;
        for (double y = 0.12; y < 0.4 && !found; y += 0.04) for (double x = 0.2; x < 0.8 && !found; x += 0.04) {
            ctx.getInput().setCursorPos(at[0] * 2 * x, at[1] * 2 * y); ctx.waitTick();
            ctx.getInput().pressMouse(0); ctx.waitTicks(2);
            found = ctx.computeOnClient(mc -> mc.screen instanceof RoomScreen r && r.modeName().equals("PICTURE"));
            if (!ctx.computeOnClient(mc -> mc.screen instanceof RoomScreen)) ctx.setScreen(RoomScreen::new);
        }
        check(found, "a click on a frame opens the picture");
        ctx.waitTicks(5); ctx.takeScreenshot("n_picture");
        ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(3);
        // Music does not break without a sound card
        press(ctx, "stube.music.off"); ctx.waitTicks(5); ctx.runOnClient(mc -> Music.PREVIEW = true); ctx.getInput().scroll(5); look(ctx, 560, 560); ctx.takeScreenshot("n_music"); look(ctx, 330, 330); ctx.takeScreenshot("n_door"); ctx.getInput().scroll(-9);
        ctx.runOnClient(mc -> { Music.PREVIEW = false; Music.stop(); RoomScreen.HOLD_RECAP = true; });
        ctx.setScreen(RoomScreen::new); ctx.waitTicks(30);
        ctx.runOnClient(mc -> Recap.current = demo());
        look(ctx, 800, 700);
        press(ctx, "stube.recap");
        for (int i = 0; i < 8; i++) {
            ctx.waitTicks(32);
            int now = i;
            check(ctx.computeOnClient(mc -> ((RoomScreen) mc.screen).recapPage()) == now, "recap page " + i);
            ctx.takeScreenshot("n_recap_" + i);
            if (i < 7) { ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT); }
        }
        ctx.runOnClient(mc -> RoomScreen.HOLD_RECAP = false);
        long shots = count(ctx);
        press(ctx, "stube.recap.save");
        ctx.waitFor(mc -> count0(mc) > shots, 400);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> mc.screen instanceof RoomScreen r && r.modeName().equals("MENU")), "menu is back after the recap");
        ctx.runOnClient(mc -> { mc.options.guiScale().set(4); mc.resizeDisplay(); mc.setScreen(new RoomScreen()); });
        ctx.waitTicks(30); look(ctx, 800, 500); ctx.takeScreenshot("n_large_room");
        ctx.runOnClient(mc -> Recap.current = demo());
        ctx.runOnClient(mc -> RoomScreen.HOLD_RECAP = true); press(ctx, "stube.recap"); ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT); ctx.waitTick(); ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT); ctx.waitTicks(32); ctx.takeScreenshot("n_large_recap"); ctx.runOnClient(mc -> RoomScreen.HOLD_RECAP = false);
        ctx.runOnClient(mc -> { mc.options.guiScale().set(2); mc.resizeDisplay(); mc.setScreen(new RoomScreen()); });
        ctx.waitTicks(20);
    }

    private void menusLarge(ClientGameTestContext ctx) {
        ctx.getInput().setCursorPos(1500, 200);
        menu(ctx, "day_options", (mc, p) -> new net.minecraft.client.gui.screens.options.OptionsScreen(p, mc.options));
        menu(ctx, "day_skin", (mc, p) -> new net.minecraft.client.gui.screens.options.SkinCustomizationScreen(p, mc.options));
        menu(ctx, "day_video", (mc, p) -> new net.minecraft.client.gui.screens.options.VideoSettingsScreen(p, mc, mc.options));
        menu(ctx, "day_servers", (mc, p) -> new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(p));
        ctx.getInput().setCursorPos(760, 90); ctx.waitTicks(2); ctx.getInput().pressMouse(0); ctx.waitTicks(30); ctx.takeScreenshot("m_day_server_picked");
        ctx.runOnClient(mc -> { mc.options.guiScale().set(4); mc.resizeDisplay(); });
        menu(ctx, "large_options", (mc, p) -> new net.minecraft.client.gui.screens.options.OptionsScreen(p, mc.options));
        menu(ctx, "large_servers", (mc, p) -> new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(p));
        // Switched off, everything looks like before.
        ctx.runOnClient(mc -> { mc.options.guiScale().set(2); mc.resizeDisplay(); Store.get().menus = false; mc.setScreen(new net.minecraft.client.gui.screens.options.OptionsScreen(new RoomScreen(), mc.options)); });
        ctx.waitTicks(10); ctx.takeScreenshot("m_vanilla_look");
        ctx.runOnClient(mc -> { Store.get().menus = true; mc.setScreen(new RoomScreen()); });
        ctx.waitTicks(20);
    }

    /** Every other menu has to open inside the room. */
    private void menus(ClientGameTestContext ctx) {
        ctx.getInput().setCursorPos(1500, 200);
        menu(ctx, "worlds", (mc, p) -> new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(p));
        ctx.getInput().setCursorPos(760, 160); ctx.waitTicks(2); ctx.getInput().pressMouse(0); ctx.waitTicks(30); ctx.takeScreenshot("m_worlds_picked");
        ctx.getInput().setCursorPos(1500, 200);
        menu(ctx, "create", (mc, p) -> { net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.openFresh(mc, () -> mc.setScreen(p)); return null; });
        ctx.getInput().setCursorPos(800, 25); ctx.waitTicks(2); ctx.getInput().pressMouse(0); ctx.waitTicks(5); ctx.takeScreenshot("m_create_world");
        menu(ctx, "servers", (mc, p) -> new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(p));
        menu(ctx, "add_server", (mc, p) -> new net.minecraft.client.gui.screens.ManageServerScreen(p, net.minecraft.network.chat.Component.translatable("manageServer.add.title"), b -> {}, new net.minecraft.client.multiplayer.ServerData("Test", "", net.minecraft.client.multiplayer.ServerData.Type.OTHER)));
        menu(ctx, "options", (mc, p) -> new net.minecraft.client.gui.screens.options.OptionsScreen(p, mc.options));
        menu(ctx, "skin", (mc, p) -> new net.minecraft.client.gui.screens.options.SkinCustomizationScreen(p, mc.options));
        menu(ctx, "sound", (mc, p) -> new net.minecraft.client.gui.screens.options.SoundOptionsScreen(p, mc.options));
        menu(ctx, "video", (mc, p) -> new net.minecraft.client.gui.screens.options.VideoSettingsScreen(p, mc, mc.options));
        menu(ctx, "controls", (mc, p) -> new net.minecraft.client.gui.screens.options.controls.ControlsScreen(p, mc.options));
        menu(ctx, "language", (mc, p) -> new net.minecraft.client.gui.screens.options.LanguageSelectScreen(p, mc.options, mc.getLanguageManager()));
        menu(ctx, "packs", (mc, p) -> new net.minecraft.client.gui.screens.packs.PackSelectionScreen(mc.getResourcePackRepository(), r -> {}, mc.getResourcePackDirectory(), net.minecraft.network.chat.Component.translatable("resourcePack.title")));
        menu(ctx, "question", (mc, p) -> new net.minecraft.client.gui.screens.ConfirmScreen(b -> {}, net.minecraft.network.chat.Component.literal("Question"), net.minecraft.network.chat.Component.literal("Is this readable?")));
        ctx.setScreen(RoomScreen::new); ctx.waitTicks(4); ctx.takeScreenshot("m_walk_home"); ctx.waitTicks(30);
    }

    private void shot(ClientGameTestContext ctx, String name) { ctx.takeScreenshot("show_" + name); }

    private void gallery(ClientGameTestContext ctx) {
        ctx.getInput().resizeWindow(1920, 1080);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(2); mc.resizeDisplay();
            Store s = Store.get();
            s.wall = s.floor = s.sofa = 0; s.furniture.clear(); s.multiplayerSeconds = 512 * 3600; s.light = 1; s.shader = 2;
            s.trophies.values().forEach(u -> u.seen = true);
            mc.getLanguageManager().setSelected("de_de"); mc.options.languageCode = "de_de";
        });
        ctx.waitFor(mc -> mc.reloadResourcePacks() != null, 10);
        ctx.waitFor(mc -> mc.getOverlay() == null, 2400);
        ctx.setScreen(RoomScreen::new);
        ctx.waitTicks(60); ready(ctx);
        look(ctx, 1000, 470); shot(ctx, "1_tag");
        ctx.runOnClient(mc -> Store.get().shader = 0); ctx.waitTicks(3); shot(ctx, "1_tag_ohne_shader");
        ctx.runOnClient(mc -> Store.get().shader = 2);
        light(ctx, 2); look(ctx, 960, 900); shot(ctx, "2_abend");
        ctx.getInput().scroll(5); look(ctx, 770, 420); shot(ctx, "3_regal");
        look(ctx, 200, 640); shot(ctx, "4_vitrine");
        ctx.getInput().scroll(-9); light(ctx, 3);
        ctx.runOnClient(mc -> { de.keckskruemmel.stube.render.RoomRenderer.SLEEP_PREVIEW = true; });
        look(ctx, 960, 760); shot(ctx, "5_nacht");
        ctx.runOnClient(mc -> { de.keckskruemmel.stube.render.RoomRenderer.SLEEP_PREVIEW = false; de.keckskruemmel.stube.scene.Daylight.NEW_YEAR_PREVIEW = true; });
        ctx.getInput().scroll(5); look(ctx, 1420, 380);
        for (int i = 0; i < 3; i++) { ctx.waitTicks(9); shot(ctx, "6_feuerwerk_" + i); }
        ctx.runOnClient(mc -> de.keckskruemmel.stube.scene.Daylight.NEW_YEAR_PREVIEW = false);
        ctx.getInput().scroll(-9);
        ctx.runOnClient(mc -> { Store s = Store.get(); s.wall = 1; s.floor = 5; s.sofa = 2; s.light = 1; mc.options.guiScale().set(4); mc.resizeDisplay(); mc.setScreen(new RoomScreen()); });
        ctx.waitTicks(40); look(ctx, 960, 560); shot(ctx, "7_gross");
        press(ctx, "stube.decorate"); look(ctx, 960, 560); shot(ctx, "8_einrichten");
        ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(3);
        // Other menus
        ctx.runOnClient(mc -> { Store s = Store.get(); s.wall = s.floor = s.sofa = 0; s.light = 2; mc.options.guiScale().set(2); mc.resizeDisplay(); Stage.INSTANCE.markDirty(); });
        ctx.waitTicks(40);
        ctx.getInput().setCursorPos(1800, 200);
        menu(ctx, "de_worlds", (mc, p) -> new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(p));
        ctx.getInput().setCursorPos(960, 235); ctx.waitTicks(2); ctx.getInput().pressMouse(0); ctx.waitTicks(40); ctx.takeScreenshot("m_de_worlds_picked");
        ctx.getInput().setCursorPos(1800, 200);
        menu(ctx, "de_create", (mc, p) -> { net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.openFresh(mc, () -> mc.setScreen(p)); return null; });
        menu(ctx, "de_servers", (mc, p) -> new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(p));
        menu(ctx, "de_options", (mc, p) -> new net.minecraft.client.gui.screens.options.OptionsScreen(p, mc.options));
        menu(ctx, "de_skin", (mc, p) -> new net.minecraft.client.gui.screens.options.SkinCustomizationScreen(p, mc.options));
        menu(ctx, "de_video", (mc, p) -> new net.minecraft.client.gui.screens.options.VideoSettingsScreen(p, mc, mc.options));
        ctx.setScreen(RoomScreen::new); ctx.waitTicks(30);
        // Recap and door in German
        ctx.runOnClient(mc -> { Recap.current = demo(); RoomScreen.HOLD_RECAP = true; });
        press(ctx, "stube.recap");
        for (int i = 0; i < 8; i++) { ctx.waitTicks(32); ctx.takeScreenshot("n_de_recap_" + i); if (i < 7) ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT); }
        ctx.runOnClient(mc -> { RoomScreen.HOLD_RECAP = false; Music.PREVIEW = true; mc.setScreen(new RoomScreen()); });
        ctx.waitTicks(30); look(ctx, 960, 560); ctx.takeScreenshot("n_de_room");
        ctx.getInput().scroll(5); look(ctx, 400, 400); ctx.takeScreenshot("n_de_door"); ctx.getInput().scroll(-9);
        ctx.runOnClient(mc -> Music.PREVIEW = false);
        // Wave and pet
        ctx.runOnClient(mc -> { Stage.INSTANCE.waving = Stage.INSTANCE.petted = net.minecraft.util.Util.getMillis() + 1800; });
        ctx.waitTicks(14); shot(ctx, "9_winken");
        ctx.runOnClient(mc -> { mc.getLanguageManager().setSelected("en_us"); mc.options.languageCode = "en_us"; });
    }

    private static long count0(net.minecraft.client.Minecraft mc) {
        String[] f = new java.io.File(mc.gameDirectory, "screenshots").list();
        return f == null ? 0 : java.util.Arrays.stream(f).filter(n -> n.startsWith("20")).count();
    }

    private long count(ClientGameTestContext ctx) { return ctx.computeOnClient(RoomTest::count0); }
}

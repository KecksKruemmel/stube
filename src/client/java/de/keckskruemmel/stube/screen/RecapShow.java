package de.keckskruemmel.stube.screen;

import de.keckskruemmel.stube.data.Recap;
import de.keckskruemmel.stube.data.TrophyTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

/** Tells the story of all your worlds in a few cards. */
final class RecapShow {
    private enum Page {
        INTRO("home"), HOURS("fire"), TRAVEL("window"), MINED("shelf"), MOBS("vitrine"), DEATHS("sofa"), TYPE("door"), END("home");
        final String corner;
        Page(String corner) { this.corner = corner; }
    }

    private static final int STAY = 6000, GREY = 0xFFC9B69C;
    private final Recap r = Recap.current;
    private final Recap.Type type = r.type();
    private int page;
    private long since = Util.getMillis();
    private final Locale locale;

    RecapShow(Locale locale) { this.locale = locale; }

    String corner() { return Page.values()[page].corner; }
    boolean last() { return page == Page.values().length - 1; }
    int page() { return page; }

    /** True if the page changed. */
    boolean step(int by) {
        int next = Mth.clamp(page + by, 0, Page.values().length - 1);
        since = Util.getMillis();
        if (next == page) return false;
        page = next;
        return true;
    }

    boolean tick() { return !last() && Util.getMillis() - since > STAY && step(1); }

    private float grow(int delay) {
        float u = Mth.clamp((Util.getMillis() - since - delay) / 900f, 0, 1);
        return 1 - (1 - u) * (1 - u) * (1 - u);
    }

    private String n(double v) { return NumberFormat.getIntegerInstance(locale).format(Math.round(v)); }

    private static void big(GuiGraphics g, Font font, String s, int cx, int y, float scale, int color) {
        g.pose().pushMatrix();
        g.pose().translate(cx, y);
        g.pose().scale(scale, scale);
        g.drawString(font, s, -font.width(s) / 2, 0, color, true);
        g.pose().popMatrix();
    }

    private static void centred(GuiGraphics g, Font font, Component c, int cx, int y, int w, int color) {
        for (var line : font.split(c, w)) {
            g.drawString(font, line, cx - font.width(line) / 2, y, color, true);
            y += 11;
        }
    }

    void render(GuiGraphics g, Font font, int width, int height, boolean clean) {
        int w = Math.min(330, width - 24), h = Math.min(206, height - 58), x0 = (width - w) / 2, y0 = Math.max(16, (height - h) / 2 - 8), cx = width / 2;
        g.fill(0, 0, width, height, 0x300F0A06);
        SmallButton.panel(g, x0 - 1, y0 - 1, x0 + w + 1, y0 + h + 1, 0x80FFD98A);
        SmallButton.panel(g, x0, y0, x0 + w, y0 + h, 0xF01B130D);
        int all = Page.values().length;
        if (!clean) for (int i = 0; i < all; i++) {
            int a = x0 + 8 + (w - 16) * i / all, b = x0 + 6 + (w - 16) * (i + 1) / all;
            float full = i < page || last() ? 1 : i > page ? 0 : Mth.clamp((Util.getMillis() - since) / (float) STAY, 0, 1);
            g.fill(a, y0 + 6, b, y0 + 8, 0x40FFFFFF);
            g.fill(a, y0 + 6, a + (int) ((b - a) * full), y0 + 8, SmallButton.GOLD);
        }
        int top = y0 + 18, in = w - 28;
        boolean tight = h < 170;
        int bigY = top + (tight ? 14 : 22), sub = bigY + (tight ? 30 : 42), rows = sub + (tight ? 24 : 30);
        String user = Minecraft.getInstance().getUser().getName();
        switch (Page.values()[page]) {
            case INTRO -> {
                centred(g, font, Component.translatable("stube.recap.for", user), cx, top + h / 6, in, GREY);
                float s = Math.min(3, in / (float) font.width(I18n.get("stube.recap")));
                big(g, font, I18n.get("stube.recap"), cx, top + h / 6 + 18, s * (0.85f + 0.15f * grow(0)), SmallButton.GOLD);
                centred(g, font, Component.translatable("stube.recap.worlds", r.worlds), cx, top + h / 6 + 54, in, SmallButton.CREAM);
            }
            case HOURS -> {
                centred(g, font, Component.translatable("stube.recap.hours"), cx, top, in, GREY);
                double hours = Math.max(r.seconds(), TrophyTracker.totals.seconds()) / 3600.0;
                big(g, font, n(hours * grow(100)) + " h", cx, bigY, 4, SmallButton.GOLD);
                centred(g, font, Component.translatable("stube.recap.days", n(hours / 24)), cx, sub, in, SmallButton.CREAM);
                centred(g, font, Component.translatable("stube.recap.nights", n(r.get("custom", "sleep_in_bed")), n(r.get("custom", "jump"))), cx, rows, in, GREY);
            }
            case TRAVEL -> {
                centred(g, font, Component.translatable("stube.recap.travel"), cx, top, in, GREY);
                big(g, font, n(r.kilometres() * grow(100)) + " km", cx, bigY, 4, SmallButton.GOLD);
                centred(g, font, Component.translatable("stube.recap.marathon", n(r.kilometres() / 42.195)), cx, sub, in, SmallButton.CREAM);
                List<Recap.Top> t = r.travel(3);
                for (int i = 0; i < t.size(); i++) bar(g, font, x0 + 14, rows + i * 18, in, null, Component.translatable("stat." + t.get(i).id().replace(':', '.')).getString(), n(t.get(i).count() / 100_000.0) + " km", t.get(i).count() / (float) t.getFirst().count(), i);
            }
            case MINED -> {
                centred(g, font, Component.translatable("stube.recap.mined"), cx, top, in, GREY);
                big(g, font, n(r.total("mined") * grow(100)), cx, bigY, 4, SmallButton.GOLD);
                centred(g, font, Component.translatable("stube.recap.placed", n(r.placed())), cx, sub, in, SmallButton.CREAM);
                List<Recap.Top> t = r.top("mined", 3);
                for (int i = 0; i < t.size(); i++) {
                    var b = BuiltInRegistries.BLOCK.getOptional(Identifier.tryParse(t.get(i).id()));
                    bar(g, font, x0 + 14, rows + i * 18, in, b.map(v -> new ItemStack(v.asItem())).orElse(null), b.map(v -> v.getName().getString()).orElse(t.get(i).id()), n(t.get(i).count()), t.get(i).count() / (float) t.getFirst().count(), i);
                }
            }
            case MOBS -> {
                centred(g, font, Component.translatable("stube.recap.mobs"), cx, top, in, GREY);
                big(g, font, n(r.get("custom", "mob_kills") * grow(100)), cx, bigY, 4, SmallButton.GOLD);
                centred(g, font, Component.translatable("stube.recap.bred", n(r.get("custom", "animals_bred"))), cx, sub, in, SmallButton.CREAM);
                List<Recap.Top> t = r.top("killed", 3);
                for (int i = 0; i < t.size(); i++) {
                    var e = BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.tryParse(t.get(i).id()));
                    SpawnEggItem egg = e.map(SpawnEggItem::byId).orElse(null);
                    bar(g, font, x0 + 14, rows + i * 18, in, egg == null ? null : new ItemStack(egg), e.map(v -> v.getDescription().getString()).orElse(t.get(i).id()), n(t.get(i).count()), t.get(i).count() / (float) t.getFirst().count(), i);
                }
            }
            case DEATHS -> {
                centred(g, font, Component.translatable("stube.recap.deaths"), cx, top, in, GREY);
                long d = r.get("custom", "deaths");
                big(g, font, n(d * grow(100)), cx, bigY, 4, SmallButton.GOLD);
                List<Recap.Top> t = r.top("killed_by", 1);
                String foe = t.isEmpty() ? "" : BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.tryParse(t.getFirst().id())).map(v -> v.getDescription().getString()).orElse(t.getFirst().id());
                centred(g, font, d == 0 ? Component.translatable("stube.recap.immortal") : t.isEmpty() ? Component.translatable("stube.recap.own_fault") : Component.translatable("stube.recap.foe", foe, n(t.getFirst().count())), cx, sub, in, SmallButton.CREAM);
                centred(g, font, Component.translatable("stube.recap.damage", n(r.get("custom", "damage_taken") / 20.0)), cx, rows, in, GREY);
            }
            case TYPE -> {
                centred(g, font, Component.translatable("stube.recap.type"), cx, top + 8, in, GREY);
                String name = I18n.get("stube.recap.type." + type.name().toLowerCase(Locale.ROOT));
                big(g, font, name, cx, bigY + 8, Math.min(3, in / (float) font.width(name)) * (0.8f + 0.2f * grow(200)), SmallButton.GOLD);
                centred(g, font, Component.translatable("stube.recap.type." + type.name().toLowerCase(Locale.ROOT) + ".text"), cx, sub + 10, in - 20, SmallButton.CREAM);
            }
            case END -> {
                big(g, font, I18n.get("stube.recap.of", user), cx, top, Math.min(1.6f, in / (float) font.width(I18n.get("stube.recap.of", user))), SmallButton.GOLD);
                String name = I18n.get("stube.recap.type." + type.name().toLowerCase(Locale.ROOT));
                centred(g, font, Component.literal(name), cx, top + 18, in, SmallButton.CREAM);
                String[][] cells = {{n(Math.max(r.seconds(), TrophyTracker.totals.seconds()) / 3600.0) + " h", "stube.recap.s.hours"}, {n(r.kilometres()) + " km", "stube.recap.s.travel"}, {n(r.total("mined")), "stube.recap.s.mined"},
                    {n(r.placed()), "stube.recap.s.placed"}, {n(r.get("custom", "mob_kills")), "stube.recap.s.mobs"}, {n(r.get("custom", "deaths")), "stube.recap.s.deaths"}};
                int step = Math.min(54, (h - 72) / 2);
                for (int i = 0; i < 6; i++) {
                    int x = x0 + 14 + in * (i % 3 * 2 + 1) / 6, y = top + 36 + i / 3 * step;
                    big(g, font, cells[i][0], x, y, Math.min(2, (in / 3f - 8) / font.width(cells[i][0])), SmallButton.CREAM);
                    centred(g, font, Component.translatable(cells[i][1]), x, y + 19, in / 3, GREY);
                }
                centred(g, font, Component.literal("Stube"), cx, y0 + h - 13, in, 0xFF8A7259);
            }
        }
    }

    private void bar(GuiGraphics g, Font font, int x, int y, int w, ItemStack icon, String name, String value, float share, int i) {
        float u = grow(250 + i * 180);
        g.fill(x, y, x + w, y + 16, 0x30FFFFFF);
        g.fill(x, y, x + (int) (w * share * u), y + 16, 0xFF6B4A2B);
        int left = x + 5;
        if (icon != null && !icon.isEmpty()) {
            g.renderItem(icon, x + 1, y);
            left = x + 21;
        }
        int right = x + w - 5 - font.width(value);
        g.drawString(font, font.plainSubstrByWidth(name, right - left - 6), left, y + 4, SmallButton.CREAM, true);
        g.drawString(font, value, right, y + 4, SmallButton.GOLD, true);
    }
}

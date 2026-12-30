package de.keckskruemmel.stube.data;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Everything that can appear in the room. Unlocked by an advancement or by total hours played. */
public enum Trophy {
    DIAMOND("story/mine_diamond", 0, Items.DIAMOND),
    ENCHANT("story/enchant_item", 0, Items.ENCHANTED_BOOK),
    ENDER_EYE("story/follow_ender_eye", 0, Items.ENDER_EYE),
    TOTEM("adventure/totem_of_undying", 0, Items.TOTEM_OF_UNDYING),
    BEACON("nether/create_beacon", 0, Items.NETHER_STAR),
    DEBRIS("nether/obtain_ancient_debris", 0, Items.ANCIENT_DEBRIS),
    TRADE("adventure/trade", 0, Items.EMERALD),
    DIET("husbandry/balanced_diet", 0, Items.ENCHANTED_GOLDEN_APPLE),
    BED("adventure/sleep_in_bed", 0, Items.RED_BED),
    NETHER("story/enter_the_nether", 0, Items.OBSIDIAN),
    PET("husbandry/tame_an_animal", 0, Items.BONE),
    FISH("husbandry/tactical_fishing", 0, Items.TROPICAL_FISH_BUCKET),
    TRIDENT("adventure/throw_trident", 0, Items.TRIDENT),
    HERO("adventure/hero_of_the_village", 0, Items.SHIELD),
    NETHERITE("nether/netherite_armor", 0, Items.NETHERITE_CHESTPLATE),
    ELYTRA("end/elytra", 0, Items.ELYTRA),
    DRAGON("end/kill_dragon", 0, Items.DRAGON_HEAD),
    JUKEBOX(null, 10, Items.JUKEBOX),
    CUP(null, 100, Items.GOLD_BLOCK);

    /** Advancement path below "minecraft:", or null if this trophy depends on hours played. */
    public final String advancement;
    public final int hours;
    public final Item icon;

    Trophy(String advancement, int hours, Item icon) {
        this.advancement = advancement;
        this.hours = hours;
        this.icon = icon;
    }

    public String key() { return name().toLowerCase(java.util.Locale.ROOT); }
    public Component title() { return Component.translatable("stube.trophy." + key()); }
    public Component hint() {
        return advancement == null ? Component.translatable("stube.hint.hours", hours) : Component.translatable("stube.hint." + key());
    }

    public static Trophy byAdvancement(String path) {
        for (Trophy t : values()) if (path.equals(t.advancement)) return t;
        return null;
    }
}

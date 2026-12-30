package de.keckskruemmel.stube.data;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;

import java.util.concurrent.ThreadLocalRandom;

/** Plays the music discs of the game in the menu. */
public final class Music {
    private static final String[] DISCS = {"cat", "blocks", "chirp", "far", "mall", "mellohi", "stal", "strad", "ward", "wait", "otherside", "relic", "pigstep", "precipice", "creator", "creator_music_box", "tears", "lava_chicken"};
    private static SoundInstance playing;
    private static int disc = -1;
    private static long started;

    private Music() {}

    /** Only used by the automated screenshots. */
    public static boolean PREVIEW;

    public static boolean on() { return playing != null || PREVIEW; }

    public static Component title() { return disc < 0 ? Component.empty() : Component.translatable("jukebox_song.minecraft." + DISCS[disc]); }

    public static void next() {
        Minecraft mc = Minecraft.getInstance();
        stop();
        disc = disc < 0 ? ThreadLocalRandom.current().nextInt(DISCS.length) : (disc + 1) % DISCS.length;
        mc.getMusicManager().stopPlaying();
        playing = new SimpleSoundInstance(Identifier.withDefaultNamespace("music_disc." + DISCS[disc]), SoundSource.RECORDS, 0.6f, 1, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
        started = Util.getMillis();
        mc.getSoundManager().play(playing);
    }

    public static void stop() {
        if (playing != null) Minecraft.getInstance().getSoundManager().stop(playing);
        playing = null;
    }

    /** Keeps the normal menu music quiet, moves on when a disc is over and stops once a world opens. */
    public static void tick(Minecraft mc) {
        if (playing == null) return;
        if (mc.level != null) {
            stop();
            return;
        }
        mc.getMusicManager().stopPlaying();
        long t = Util.getMillis() - started;
        if (t > 5000 && !mc.getSoundManager().isActive(playing)) {
            // Over after a few seconds means there is no sound at all.
            if (t < 20000) playing = null;
            else next();
        }
    }
}

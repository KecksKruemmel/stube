package de.keckskruemmel.stube.data;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.util.Util;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Asks the servers on the door who is online, the same way the server list does. */
public final class ServerWatch {
    public enum State { ASKING, ONLINE, OFFLINE }
    public record Status(State state, int online, int max) {}

    private static final int AGAIN = 60_000, PATIENCE = 10_000;
    private static final class Watch {
        ServerData data;
        long asked;
        volatile Status status = new Status(State.ASKING, 0, 0);
        volatile boolean waiting;
    }

    private static final Map<String, Watch> WATCHES = new ConcurrentHashMap<>();
    private static final ServerStatusPinger PINGER = new ServerStatusPinger();

    private ServerWatch() {}

    public static Status status(String ip) {
        Watch w = WATCHES.get(ip);
        return w == null ? new Status(State.ASKING, 0, 0) : w.status;
    }

    /** Called every tick while the room is open. */
    public static void tick(List<ServerData> servers, java.util.function.Consumer<ServerData> newIcon) {
        PINGER.tick();
        long now = Util.getMillis();
        for (ServerData shown : servers) {
            Watch w = WATCHES.computeIfAbsent(shown.ip, k -> new Watch());
            if (w.waiting) {
                if (w.data.players != null) {
                    w.status = new Status(State.ONLINE, w.data.players.online(), w.data.players.max());
                    w.waiting = false;
                } else if (now - w.asked > PATIENCE) {
                    w.status = new Status(State.OFFLINE, 0, 0);
                    w.waiting = false;
                }
                continue;
            }
            if (w.asked != 0 && now - w.asked < AGAIN) continue;
            w.asked = now;
            w.waiting = true;
            ServerData copy = new ServerData(shown.name, shown.ip, shown.type());
            copy.setIconBytes(shown.getIconBytes());
            w.data = copy;
            Util.ioPool().execute(() -> {
                try {
                    PINGER.pingServer(copy, () -> Minecraft.getInstance().execute(() -> newIcon.accept(copy)), () -> {}, EventLoopGroupHolder.remote(Minecraft.getInstance().options.useNativeTransport()));
                } catch (Exception e) {
                    if (w.data != copy) return;
                    w.status = new Status(State.OFFLINE, 0, 0);
                    w.waiting = false;
                }
            });
        }
    }

    /** Leaving the room cuts open questions off, so they are asked again next time. */
    public static void quiet() {
        for (Watch w : WATCHES.values()) if (w.waiting) {
            w.waiting = false;
            w.asked = 0;
        }
        PINGER.removeAll();
    }

    /** Only used by the automated screenshots. */
    public static void preview(String ip, int online, int max) {
        Watch w = WATCHES.computeIfAbsent(ip, k -> new Watch());
        w.asked = Util.getMillis() + 86_400_000L;
        w.waiting = false;
        w.status = new Status(online < 0 ? State.OFFLINE : State.ONLINE, Math.max(0, online), max);
    }
}

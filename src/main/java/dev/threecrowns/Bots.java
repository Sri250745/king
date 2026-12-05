package dev.threecrowns;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;

/** Talks to the VexBot mod through its public API (same calls the Kingdoms mod uses). */
final class Bots {
    static boolean ok;
    private static Method spawnBot, despawnBot, hunt, resolveBot, lookAt, kitExists, kitLoad, kitLoadEnder, setPending;

    static void init() {
        try {
            Class<?> api = Class.forName("vexbot.api.VexBotApi");
            spawnBot   = api.getMethod("spawnBot", MinecraftServer.class, String.class, Vec3.class, float.class, String.class);
            despawnBot = api.getMethod("despawnBot", MinecraftServer.class, String.class);
            hunt       = api.getMethod("hunt", String.class, String.class);
            resolveBot = api.getMethod("resolveBot", MinecraftServer.class, String.class);
            lookAt     = api.getMethod("lookAt", String.class, String.class);
            Class<?> km = Class.forName("vexbot.kit.KitManager");
            kitExists    = km.getMethod("exists", MinecraftServer.class, String.class);
            kitLoad      = km.getMethod("load", MinecraftServer.class, String.class);
            kitLoadEnder = km.getMethod("loadEnder", MinecraftServer.class, String.class);
            Class<?> bm = Class.forName("vexbot.bot.BotManager");
            setPending = bm.getMethod("setPendingKit", String.class, ItemStack[].class, ItemStack[].class);
            ok = true;
            ThreeCrowns.LOG.info("VexBot connected.");
        } catch (Throwable t) {
            ok = false;
            ThreeCrowns.LOG.warn("VexBot API not found or different version: {}", t.toString());
        }
    }

    private static Object call(Method m, Object... args) {
        try { return m.invoke(null, args); } catch (Throwable t) { return null; }
    }

    static ServerPlayer get(MinecraftServer s, String name) {
        Object o = call(resolveBot, s, name);
        return o instanceof ServerPlayer sp ? sp : null;
    }

    static boolean spawn(MinecraftServer s, String name, String kit, String dim, double x, double y, double z) {
        if (!ok) return false;
        try {
            if (kit != null && Boolean.TRUE.equals(call(kitExists, s, kit))) {
                Object k = call(kitLoad, s, kit);
                Object e = call(kitLoadEnder, s, kit);
                if (k != null) call(setPending, name, k, e);
            }
        } catch (Throwable ignored) {}
        Vec3 pos = new Vec3(x, y, z);
        String shortDim = dim.substring(dim.indexOf(':') + 1);
        for (String d : new String[]{dim, shortDim}) {
            if (Boolean.TRUE.equals(call(spawnBot, s, name, pos, 0f, d))) return true;
        }
        return false;
    }

    static void despawn(MinecraftServer s, String name) { if (ok) call(despawnBot, s, name); }
    static void hunt(String attacker, String target) { if (ok) call(hunt, attacker, target); }
    static void lookAt(String bot, String target) { if (ok) call(lookAt, bot, target); }
}

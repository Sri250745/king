package dev.threecrowns;

import net.minecraft.server.MinecraftServer;

final class Cmd {
    static boolean run(MinecraftServer s, String command) {
        try {
            return s.getCommands().getDispatcher().execute(command, s.createCommandSourceStack()) > 0;
        } catch (Throwable t) {
            ThreeCrowns.LOG.debug("command failed: {} ({})", command, t.toString());
            return false;
        }
    }
}

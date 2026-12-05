package dev.threecrowns;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ThreeCrowns implements ModInitializer {
    static final Logger LOG = LoggerFactory.getLogger("threecrowns");
    private final Story story = new Story();

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(story::tick);

        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> dispatcher.register(
            Commands.literal("crown")
                .then(Commands.literal("start").executes(c -> { story.start(c.getSource().getServer()); return 1; }))
                .then(Commands.literal("stop").executes(c -> { story.stop(c.getSource().getServer()); return 1; }))
                .then(Commands.literal("status").executes(c -> {
                    c.getSource().sendSuccess(() -> Component.literal(story.status()), false); return 1; }))
                .then(Commands.literal("phase").then(Commands.argument("name", StringArgumentType.word()).executes(c -> {
                    String n = StringArgumentType.getString(c, "name");
                    if (!story.jump(c.getSource().getServer(), n)) {
                        c.getSource().sendFailure(Component.literal("Phases: peace, tension, split, coronation, war_nether, war_end, surrender, done"));
                        return 0;
                    }
                    return 1; })))
                .then(Commands.literal("tp").then(Commands.argument("place", StringArgumentType.word()).executes(c -> {
                    Places.Spot spot = Places.byId(StringArgumentType.getString(c, "place"));
                    ServerPlayer p = c.getSource().getPlayer();
                    if (spot == null || p == null) {
                        c.getSource().sendFailure(Component.literal("Places: zam, council, cinder, clown, end"));
                        return 0;
                    }
                    story.tpPlayer(c.getSource().getServer(), p, spot);
                    return 1; })))
        ));
        LOG.info("Three Crowns loaded. Type /crown start in a world.");
    }
}

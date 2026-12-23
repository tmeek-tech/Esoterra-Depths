package com.explorationremix.devtools;

import com.explorationremix.world.gen.FarLand;
import com.explorationremix.world.gen.FarRows;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.function.Function;

/**
 * {@code /depths farland whole|surface|from <y>|auto} (0.45.7): has Distant Horizons make its far chunks whole, or only
 * from a height up, for a test on a server; {@code auto} hands that back to the player's own game (world.gen.FarLand).
 */
final class FarLandCommands {
    @Nullable private static Function<Object, FarRows> own;
    private static boolean forced;

    private FarLandCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("farland")
                .then(Commands.literal("whole").executes(c -> force(c.getSource(), null, "whole")))
                .then(Commands.literal("surface").executes(c -> force(c.getSource(), FarLand.surfaceRows(), "from the pack's floor up")))
                .then(Commands.literal("from").then(Commands.argument("y", IntegerArgumentType.integer(-2032, 304)).executes(c -> {
                    FarRows rows = FarLand.from(IntegerArgumentType.getInteger(c, "y"));
                    return force(c.getSource(), rows, "from " + rows.getMinBuildHeight() + " up");
                })))
                .then(Commands.literal("auto").executes(c -> {
                    if (forced) FarLand.choose(own);
                    forced = false;
                    return say(c.getSource(), "in the rows that can be seen from where you are");
                }));
    }

    private static int force(CommandSourceStack source, @Nullable FarRows rows, String how) {
        if (!forced) own = FarLand.chooser();
        forced = true;
        FarLand.choose(event -> rows);
        return say(source, how);
    }

    private static int say(CommandSourceStack source, String how) {
        source.sendSuccess(() -> Component.literal("Far chunks are made " + how), false);
        return 1;
    }
}

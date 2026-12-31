package com.explorationremix.world.surface.land;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

import javax.annotation.Nullable;

/**
 * The thin layers of sand a chunk gets (0.50.8), an eighth of a block each, of Immersive Weathering's blocks. Nothing takes root in them, so they are
 * worked out with the ground that they lie on and laid last of all, by {@link FineSandFeature}, round whatever has come up in the meantime. All of a
 * chunk's features are placed one after another by one thread, which keeps them until then.
 */
public final class FineSand {
    private static final ThreadLocal<FineSand> KEPT = new ThreadLocal<>();

    private final ChunkPos chunk;
    /** How many eighths of a block lie on each column, on which block, and whether that may be bare rock. */
    private final byte[] deep = new byte[256];
    private final int[] on = new int[256];
    private final boolean[] rock = new boolean[256];

    private FineSand(ChunkPos chunk) { this.chunk = chunk; }

    /** What this thread has worked out for a chunk so far. */
    static FineSand of(ChunkPos chunk) {
        FineSand s = KEPT.get();
        if (s == null || !s.chunk.equals(chunk)) KEPT.set(s = new FineSand(chunk));
        return s;
    }

    /** A chunk's ground is begun: nothing lies on it yet. */
    static void begin(ChunkPos chunk) {
        FineSand s = KEPT.get();
        if (s != null && s.chunk.equals(chunk)) KEPT.remove();
    }

    /** Takes a chunk's layers to lay them; null where it has none. */
    @Nullable
    static FineSand take(ChunkPos chunk) {
        FineSand s = KEPT.get();
        KEPT.remove();
        return s != null && s.chunk.equals(chunk) ? s : null;
    }

    private static int at(int x, int z) { return (x & 15) << 4 | z & 15; }

    void lay(BlockPos on, int eighths, boolean rock) {
        int i = at(on.getX(), on.getZ());
        this.on[i] = on.getY();
        this.deep[i] = (byte) eighths;
        this.rock[i] = rock;
    }

    int deep(int x, int z) { return deep[at(x, z)]; }

    int on(int x, int z) { return on[at(x, z)]; }

    /** Whether red sand lies there on bare rock, and not sand on sand. */
    boolean rock(int x, int z) { return rock[at(x, z)]; }

    /** How far thin sand will reach over the top block of a column in the chunk this thread makes, in blocks: 0 to 7/8. */
    public static double over(int x, int z) {
        FineSand s = KEPT.get();
        return s == null || x >> 4 != s.chunk.x || z >> 4 != s.chunk.z ? 0 : s.deep(x, z) / 8.0;
    }

    /** The blocks of one to seven layers of a sand, or null without Immersive Weathering. */
    private record Layers(@Nullable BlockState[] pale, @Nullable BlockState[] red) {
        static final Layers KNOWN = new Layers(of("sand_layer_block"), of("red_sand_layer_block"));

        @Nullable
        private static BlockState[] of(String name) {
            Block b = BuiltInRegistries.BLOCK.getOptional(new ResourceLocation("immersive_weathering", name)).orElse(null);
            if (b == null || !(b.getStateDefinition().getProperty("layers") instanceof IntegerProperty layers) || !layers.getPossibleValues().contains(7)) return null;
            BlockState[] s = new BlockState[8];
            for (int i = 1; i < 8; i++) s[i] = b.defaultBlockState().setValue(layers, i);
            return s;
        }
    }

    /** Whether there are such layers in this game. Not to be asked before all blocks are known. */
    static boolean known() { return Layers.KNOWN.pale != null && Layers.KNOWN.red != null; }

    static BlockState layer(boolean red, int eighths) { return (red ? Layers.KNOWN.red : Layers.KNOWN.pale)[eighths]; }
}

package com.explorationremix.world.feature;

import com.explorationremix.registry.ERElements;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.ElementDecor;
import com.explorationremix.world.terrain.ReefDecor;
import com.explorationremix.world.terrain.Terrain;
import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.registries.RegistryObject;

import java.util.Set;

/**
 * What stands in the element caves (0.47.0): puts down what {@link ElementDecor} plans for a chunk of the Blue Reaches and the Deep Gardens, the
 * Kunzite Halls' great crystals, the grottoes' mica and pollucite, the hollows' uranium minerals and their reactor, and what
 * {@link ReefDecor} plans for the Basalt Galleries' halls of metal. Once per chunk, after the ways are opened, so that
 * everything grows on the rock the chunk ends up with.
 */
public final class ElementCavesFeature extends Feature<NoneFeatureConfiguration> {
    /** The thin yellow-green film Esoterra: Core grows by its uranium ores; the hollows have it with that mod, and nothing there without. */
    private static final ResourceLocation AUTUNITE_CRUST = new ResourceLocation("esoterra_core", "autunite_crust");

    public ElementCavesFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        Terrain t = DeepWorld.terrain();
        if (t == null || !DeepWorld.installed()) return false;
        ChunkPos cp = new ChunkPos(ctx.origin());
        Canvas canvas = new Canvas(ctx.level());
        return ElementDecor.chunk(t, cp.x, cp.z, canvas) + ReefDecor.chunk(t, cp.x, cp.z, canvas) > 0;
    }

    /** The world as the plan reads and writes it. */
    private static final class Canvas implements ElementDecor.World {
        private final WorldGenLevel level;
        private final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        private final Reference2IntOpenHashMap<BlockState> kinds = new Reference2IntOpenHashMap<>();
        private final Block autunite = BuiltInRegistries.BLOCK.getOptional(AUTUNITE_CRUST).orElse(null);
        private static final Set<RegistryObject<Block>> ORES = Set.of(ERElements.PITCHBLENDE, ERElements.GUMMITE, ERElements.CHROMITITE, ERElements.PLATINUM_REEF,
                ERElements.PENTLANDITE, ERElements.MOLTEN_PENTLANDITE, ERElements.COBALTITE_ORE);

        private Canvas(WorldGenLevel level) {
            this.level = level;
            kinds.defaultReturnValue(Integer.MIN_VALUE);
        }

        @Override
        public int at(int x, int y, int z) {
            BlockState s = level.getBlockState(p.set(x, y, z));
            int k = kinds.getInt(s);
            if (k == Integer.MIN_VALUE) kinds.put(s, k = kind(s));
            return k;
        }

        private static int kind(BlockState s) {
            if (s.isAir()) return AIR;
            if (s.is(Blocks.WATER)) return s.getFluidState().is(FluidTags.WATER) && s.getFluidState().isSource() ? WATER : -1;
            for (RegistryObject<Block> ore : ORES) if (s.is(ore.get())) return ORE;
            return s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? ROCK : -1;
        }

        @Override
        public void put(int x, int y, int z, ElementDecor.What what, int dir) {
            p.set(x, y, z);
            switch (what) {
                case KUNZITE_CRYSTAL -> rock(ERElements.KUNZITE_CRYSTAL.get());
                case HIDDENITE_CRYSTAL -> rock(ERElements.HIDDENITE_CRYSTAL.get());
                case SPODUMENE_CRYSTAL -> rock(ERElements.SPODUMENE_CRYSTAL.get());
                case SMALL_KUNZITE -> crystal(ERElements.SMALL_KUNZITE_BUD.get(), dir);
                case MEDIUM_KUNZITE -> crystal(ERElements.MEDIUM_KUNZITE_BUD.get(), dir);
                case LARGE_KUNZITE -> crystal(ERElements.LARGE_KUNZITE_BUD.get(), dir);
                case KUNZITE -> crystal(ERElements.KUNZITE_CLUSTER.get(), dir);
                case HIDDENITE -> crystal(ERElements.HIDDENITE_CLUSTER.get(), dir);
                case MICA_BOOKS -> crystal(ERElements.LEPIDOLITE_BOOKS.get(), dir);
                case NEEDLES -> crystal(ERElements.SKLODOWSKITE.get(), dir);
                case PLATES -> crystal(ERElements.TORBERNITE.get(), dir);
                case CRUST -> film(autunite, dir ^ 1);
                case POLLUCITE -> rock(ERElements.POLLUCITE.get());
                case LEPIDOLITE -> rock(ERElements.LEPIDOLITE.get());
                case REACTOR -> {
                    rock(ERElements.REACTOR_PITCHBLENDE.get());
                    // it looks at the clock soon after its chunk wakes
                    level.scheduleTick(p.immutable(), ERElements.REACTOR_PITCHBLENDE.get(), 20);
                }
                case CLAY -> rock(Blocks.CLAY);
                case PITCHBLENDE -> rock(ERElements.PITCHBLENDE.get());
                case GUMMITE -> rock(ERElements.GUMMITE.get());
                case CLEAVELANDITE -> rock(ERElements.CLEAVELANDITE.get());
                case GRAPHIC_GRANITE -> rock(ERElements.GRAPHIC_GRANITE.get());
                case RUBY_BUD -> crystal(ERElements.RUBY_BUD.get(), dir);
                case RUBY -> crystal(ERElements.RUBY_CLUSTER.get(), dir);
                case UVAROVITE -> film(ERElements.UVAROVITE.get(), dir ^ 1);
                case PENTLANDITE -> rock(ERElements.PENTLANDITE.get());
                case MOLTEN_PENTLANDITE -> rock(ERElements.MOLTEN_PENTLANDITE.get());
                case NICKEL_BLOOM -> film(ERElements.NICKEL_BLOOM.get(), dir ^ 1);
                case COBALT_BLOOM -> crystal(ERElements.COBALT_BLOOM.get(), dir);
                case COBALT_CRUST -> film(ERElements.COBALT_CRUST.get(), dir ^ 1);
            }
        }

        private void rock(Block b) { level.setBlock(p, b.defaultBlockState(), 2); }

        /** A crystal pointing to the side {@code out}, holding the water it stands in. */
        private void crystal(Block b, int out) {
            boolean water = level.getFluidState(p).is(Fluids.WATER);
            BlockState s = b.defaultBlockState().setValue(AmethystClusterBlock.FACING, Direction.from3DDataValue(out)).setValue(AmethystClusterBlock.WATERLOGGED, water);
            if (!s.canSurvive(level, p)) return;
            level.setBlock(p, s, 2);
            if (water) level.scheduleTick(p.immutable(), Fluids.WATER, 0);
        }

        /** A film on the rock on side {@code on}, beside any of it there is on the others; none for a block that is not there. */
        private void film(Block b, int on) {
            if (b == null) return;
            BlockState here = level.getBlockState(p), s = here.is(b) ? here : b.defaultBlockState();
            var face = MultifaceBlock.getFaceProperty(Direction.from3DDataValue(on));
            if (!s.hasProperty(face)) return;
            s = s.setValue(face, true);
            if (s.canSurvive(level, p)) level.setBlock(p, s, 2);
        }
    }
}

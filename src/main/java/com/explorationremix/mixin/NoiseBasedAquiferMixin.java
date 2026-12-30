package com.explorationremix.mixin;

import com.explorationremix.mixin.accessor.FluidStatusAccessor;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.density.CellSpans;
import com.explorationremix.world.density.GroundBeard;
import com.explorationremix.world.gen.ColumnQuery;
import com.explorationremix.world.gen.DeepMaterials;
import com.explorationremix.world.gen.FarRows;
import com.explorationremix.world.gen.GardensBlocks;
import com.explorationremix.world.terrain.Entrances;
import com.explorationremix.world.terrain.UpperShapes;
import com.explorationremix.world.terrain.Terrain;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Below the pack's old floor, the deep world decides every block while the noise is filled: each layer's flat water
 * (or lava) table instead of vanilla's aquifers, band stone, bedrock, and the deep rock of each layer. Rock near open
 * space is left as stone for the surface pass, which dresses it per biome. Above the old floor, in the upper caves,
 * vanilla's aquifers stay but never hold lava: the lava lakes it would put at the bottom of the pack's caves are water.
 */
@Mixin(Aquifer.NoiseBasedAquifer.class)
public abstract class NoiseBasedAquiferMixin implements FarRows.Fluids, CellSpans.Fluids {
    @Shadow @Final private NoiseChunk noiseChunk;
    @Shadow @Final private Aquifer.FluidPicker globalFluidPicker;
    @Shadow protected boolean shouldScheduleFluidUpdate;
    @Shadow @Final protected int minGridX;
    @Shadow @Final protected int minGridY;
    @Shadow @Final protected int minGridZ;
    /** A chunk of far land's: the deepened overworld's, though its grid starts at the lowest row it holds (0.45.7). */
    @Unique private boolean er$far;

    /** The height from which whatever is not rock is air, once asked ({@link CellSpans}, 0.45.7). */
    @Unique private int er$skyline;
    @Unique private boolean er$skylineAsked;

    @Override
    public void er$farRows() { er$far = true; }

    /** Whether this is the deepened overworld: its aquifer grid starts at the deep floor. */
    @Unique
    private boolean er$deep(Terrain t) { return er$far || minGridY == Math.floorDiv(t.shape.floorY, 12) - 1; }

    @Override
    public int er$skyline() {
        if (!er$skylineAsked) {
            er$skylineAsked = true;
            er$skyline = er$findSkyline();
        }
        return er$skyline;
    }

    /** Over the pack's floor the density only says rock or not; below it, the deep world dresses rock by it too. */
    @Override
    public int er$plainRock() {
        Terrain t = DeepWorld.terrain();
        return t == null || !DeepWorld.installed() || !er$deep(t) ? CellSpans.NOWHERE : t.shape.packFloor;
    }

    /**
     * Over the sea, over the pack's ground at every place one of vanilla's water tables near the chunk may have its
     * middle (none stands higher than the ground there), and five blocks up, where the walls of rock that vanilla puts
     * between two tables end; and over everything of our own in the chunk's columns.
     */
    @Unique
    private int er$findSkyline() {
        Terrain t = DeepWorld.terrain();
        if (!CellSpans.enabled || t == null || !DeepWorld.installed() || DeepWorld.entrances() != null || !er$deep(t)) return CellSpans.NOWHERE;
        if (!(noiseChunk instanceof CellSpans.Noise n) || n.er$width() != 16) return CellSpans.NOWHERE;
        int x0 = minGridX + 1 << 4, z0 = minGridZ + 1 << 4;
        int table = ((FluidStatusAccessor) (Object) globalFluidPicker.computeFluid(x0, 4096, z0)).er$level();
        for (int x = x0 - 16; x <= x0 + 16; x += 16)
            for (int z = z0 - 16; z <= z0 + 16; z += 16)
                for (int i = 0; i < 9; i++) {
                    int ground = noiseChunk.preliminarySurfaceLevel(x + i % 3 * 4, z + i / 3 * 4);
                    if (ground != Integer.MAX_VALUE) table = Math.max(table, ground);
                }
        int sky = Math.max(table + 5, t.shape.packFloor + Terrain.UPPER_FLUIDS + 1);
        UpperShapes s = DeepWorld.shapes();
        if (s != null)
            for (int x = x0; x < x0 + 16; x++)
                for (int z = z0; z < z0 + 16; z++) sky = Math.max(sky, s.top(x, z) + 1);
        return sky;
    }

    @Inject(method = "computeSubstance", at = @At("HEAD"), cancellable = true)
    private void er$deepSubstance(DensityFunction.FunctionContext ctx, double density, CallbackInfoReturnable<BlockState> cir) {
        Terrain t = DeepWorld.terrain();
        if (t == null || !DeepWorld.installed()) return;
        if (!er$deep(t)) return;
        int y = ctx.blockY();
        if (y >= t.shape.packFloor) {
            // The den gates' landings and ramps, the Silver Fern Rift and the Ivory Root Cavern are carved out of the
            // pack's caves, where vanilla floods everything near the old floor with lava. Around them the deep world
            // decides: their own stream or lake, and air above it, so no lava pools sit where water belongs. The
            // entrances' chambers likewise hold their own streams and pools, and vanilla never floods one that happens
            // to lie below sea level.
            if (density <= 0.0) {
                if (y >= er$skyline()) {
                    this.shouldScheduleFluidUpdate = false;
                    cir.setReturnValue(DeepMaterials.AIR);
                    return;
                }
                // where the land was cut back for a building there is no water left of what the rock held (0.49.4)
                GroundBeard ground = GroundBeard.of(noiseChunk);
                if (ground != null && ground.cleared(ctx.blockX(), y, ctx.blockZ())) {
                    this.shouldScheduleFluidUpdate = false;
                    cir.setReturnValue(DeepMaterials.AIR);
                    return;
                }
                int f = t.upperFluid(ctx.blockX(), y, ctx.blockZ());
                boolean flow = false;
                if (f < 0) {
                    Entrances e = DeepWorld.entrances();
                    if (e != null) {
                        int ef = e.fluid(ctx.blockX(), y, ctx.blockZ());
                        if (ef >= 0) f = ef == Entrances.WATER ? Terrain.WATER : Terrain.AIR;
                    }
                    UpperShapes s = DeepWorld.shapes();
                    if (s != null) {
                        // The noise shapes' pools, streams and lakes lie still in rock that holds them; only a
                        // spring's water flows as the chunk finishes, down the rift's wall.
                        int sf = s.fluid(ctx.blockX(), y, ctx.blockZ());
                        if (sf >= 0) {
                            f = sf == UpperShapes.AIR ? Terrain.AIR : Terrain.WATER;
                            flow = sf == UpperShapes.SPRING;
                        }
                    }
                }
                if (f >= 0) {
                    this.shouldScheduleFluidUpdate = flow;
                    cir.setReturnValue(f == Terrain.WATER ? DeepMaterials.WATER : DeepMaterials.AIR);
                }
            }
            return;
        }
        this.shouldScheduleFluidUpdate = false;
        // the Deep Gardens' vent field decides every block of its layer itself (its oil pools never tick); a column
        // search that keeps no column reads the layer as its rock (ColumnQuery: it holds nothing such a search looks for)
        if (t.gardens != null && t.shape.layerAt(y) == Terrain.GARDENS) {
            cir.setReturnValue(ColumnQuery.asking(ctx) ? GardensBlocks.rock() : GardensBlocks.state(t, ctx.blockX(), y, ctx.blockZ()));
            return;
        }
        if (density > 0.0) {
            cir.setReturnValue(DeepMaterials.solid(t, ctx.blockX(), y, ctx.blockZ(), density));
            return;
        }
        int f = t.fluidAt(ctx.blockX(), y, ctx.blockZ());
        cir.setReturnValue(f == Terrain.WATER ? DeepMaterials.WATER : f == Terrain.LAVA ? DeepMaterials.LAVA : DeepMaterials.AIR);
    }

    /**
     * The upper caves are safe: wherever vanilla's aquifer would leave lava above the old floor, it leaves water. Where
     * the Upper Caves grow from noise, the pack's water beside their open space or over it stays rock instead, so the
     * pack's lakes end at a wall of stone rather than standing as a wall of water (or hanging over a tunnel); so does
     * the pack's water at the edge of the den gates' dry zone.
     */
    @Inject(method = "computeSubstance", at = @At("RETURN"), cancellable = true)
    private void er$noUpperLava(DensityFunction.FunctionContext ctx, double density, CallbackInfoReturnable<BlockState> cir) {
        BlockState s = cir.getReturnValue();
        if (s == null) return;
        boolean lava = s.is(Blocks.LAVA);
        if (!lava && !s.is(Blocks.WATER)) return;
        Terrain t = DeepWorld.terrain();
        if (t == null || !DeepWorld.installed() || !er$deep(t)) return;
        if (ctx.blockY() < t.shape.packFloor) return;
        UpperShapes shapes = DeepWorld.shapes();
        if (shapes != null && shapes.besideOpen(ctx.blockX(), ctx.blockY(), ctx.blockZ())) {
            this.shouldScheduleFluidUpdate = false;
            cir.setReturnValue(null);
            return;
        }
        // The den gates keep the pack's caves dry close to their landings, ramps and rifts (the head of this class):
        // the pack's water just outside that, or over it where the dry zone stops, is rock, so its lakes end at a wall
        // of stone rather than a wall of water.
        int y = ctx.blockY();
        if (y <= t.shape.packFloor + 56 && t.denDryDist(ctx.blockX(), y, ctx.blockZ()) < Terrain.DEN_SHELL) {
            this.shouldScheduleFluidUpdate = false;
            cir.setReturnValue(null);
            return;
        }
        if (lava) cir.setReturnValue(DeepMaterials.WATER);
    }
}

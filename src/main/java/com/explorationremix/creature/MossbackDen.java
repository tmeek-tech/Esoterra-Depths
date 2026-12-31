package com.explorationremix.creature;

import com.explorationremix.creature.climb.ClimbNodeEvaluator;
import com.explorationremix.registry.EREntities;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.MadeLand;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.terrain.Plans;
import com.explorationremix.world.terrain.Route;
import com.explorationremix.world.terrain.Terrain;
import com.explorationremix.world.terrain.UpperShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * A Mossback's den: a patch of trampled moss and gnawed bone on the upper landing of a den gate, the way down from the
 * Upper Caves to the Blue Reaches. A den keeps a family: a guard that never leaves it, so the den is always a fight,
 * and one roamer for each of the den's hunting grounds out in the Upper Caves (0.38.4, {@link MossbackGrounds}; before,
 * four to six in all, the roamers out on forays from the den), which lives and hunts in its ground and comes home only
 * to bring the den what it catches, which is how a player finds the gate. The guard is set down with the den as its
 * chunk is made (0.17.0) and each roamer in its own ground as the caves there are made, so they are about before anyone
 * comes, as the animals a world starts with are. When the guard dies the roamers are called home and the first back
 * takes its place; a ground whose roamer is lost is owed another a day later, which comes out of the den and walks out
 * to it; and when the whole family is gone the den lies empty for a few in-game days before a new family moves in. A
 * den brings its owed lizards out one at a time while it is in the loaded world, never with a player close by or in
 * sight of it. Breaking the den drops nothing.
 *
 * <p>Who belongs to which den is kept in the level's {@link DenRegistry}, not in the den, so deaths and check-ins
 * far from home count while the den's chunk is unloaded. A den that is not on a den gate's landing (the plain
 * plant-cave dens of 0.6.0, in worlds made then) takes itself away on its first tick; its lizard roams on as a stray.
 */
public class MossbackDen extends BaseEntityBlock {
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1, 16);
    /** A frost family's den, drawn in frost moss to match its nest (0.28.6: DenLairFeature sets it with the nest). */
    public static final BooleanProperty FROST = BooleanProperty.create("frost");
    /** How long a den lies empty after its whole family is gone: three in-game days. */
    public static final long EMPTY_TICKS = 3 * 24000L;
    /** A member killed while the rest of its family lives is replaced after this long (an in-game day). */
    public static final long REFILL_TICKS = 24000L;
    /**
     * A member the den has looked for this long, where it was last seen and with that place loaded, without finding it
     * is lost (gone without dying where the den would hear of it). One frozen in an unloaded chunk is never lost.
     */
    static final long LOST_TICKS = 6000L;
    /** A den this near a den gate's upper landing centre (blocks across) and its floor (blocks up or down) is that gate's. */
    static final double GATE_REACH = 24.0, GATE_DEPTH = 10.0;
    /** No lizard comes out of the den with a player this near it, or one this near with a clear view of the spot. */
    static final double SPAWN_NEAR = 16.0, SPAWN_SEEN = 64.0;
    /**
     * A hunting ground that no member holds, watched this long with all its reach in the ticking world, without its
     * roamer checking in: none was set down there (its caves were made before 0.38.4, or had no room for one), and the
     * den owes it a roamer. One set down there checks in within seconds of its chunk ticking.
     */
    static final int CLAIM_TICKS = 600;
    private static final int PASS = 40;

    public MossbackDen(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FROST, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FROST); }

    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Tile(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, EREntities.DEN_TILE.get(), (l, p, s, t) -> t.tick((ServerLevel) l));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        // the den itself is gone: so is its record, and its family become strays as they check in
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel sl) DenRegistry.get(sl).remove(pos);
        super.onRemove(state, level, pos, newState, moved);
    }

    // ------------------------------------------------------------------------------------------------ the den's place

    /** The den gate whose upper landing a den here lies on, or null off every one (or with no deep world). */
    @Nullable
    static Plans.Gate gateOf(Level level, BlockPos pos) {
        Terrain t = DeepWorld.installed() ? DeepWorld.terrain() : null;
        if (t == null || level.dimension() != Level.OVERWORLD) return null;
        double x = pos.getX() + 1.0, z = pos.getZ() + 1.0;           // the middle of the den's two by two
        Plans.Gate g = t.plans.nearestDenGate(x, z);
        return g != null && Math.hypot(x - g.ux, z - g.uz) <= GATE_REACH && Math.abs(pos.getY() - g.uFloor) <= GATE_DEPTH ? g : null;
    }

    /** Whether a den here lies on a den gate's upper landing (the only dens there are, from 0.6.1 on). */
    static boolean isGateDen(ServerLevel level, BlockPos pos) {
        return gateOf(level, pos) != null;
    }

    /** The hunting grounds of a den here: its gate's ({@link MossbackGrounds#ofGate}), none off a den gate. */
    static List<MossbackGrounds.Ground> groundsOf(Level level, BlockPos pos) {
        Plans.Gate g = gateOf(level, pos);
        return g == null ? List.of() : MossbackGrounds.of(DeepWorld.terrain()).ofGate(g);
    }

    /** A den's whole family: its guard and a roamer for each of its hunting grounds. */
    public static int familySize(Level level, BlockPos pos) {
        return 1 + groundsOf(level, pos).size();
    }

    /**
     * Where the roamer of hunting ground {@code id} lives: the ground's middle, at its height in the Upper Caves. Null
     * when it is none of this world's grounds (no deep world, or no ground of that id).
     */
    @Nullable
    static BlockPos groundHome(long id) {
        Terrain t = DeepWorld.installed() ? DeepWorld.terrain() : null;
        SurfaceOracle above = DeepWorld.oracle();
        if (t == null || above == null || id == 0) return null;
        MossbackGrounds grounds = MossbackGrounds.of(t);
        MossbackGrounds.Ground g = grounds.byId(id);
        return g == null ? null : new BlockPos(g.x(), grounds.height(g, above), g.z());
    }

    /**
     * Whether a den's family is the frost cousin. The den lies on the pack's old floor, often in a biome that says
     * nothing of the cold (dripstone caves, or the pack's own cave biome there), so the biome at the den alone would
     * miss most dens under snowy ground. The Frost Fern Grotto itself is chosen by the ground above it being cold
     * (the surface biome is one snow falls on), so the den asks that too: a family is frost where the grotto would be.
     */
    static boolean coldDen(ServerLevelAccessor level, BlockPos pos) {
        return MossbackEntity.isColdPlace(level, pos) || coldAbove(pos.getX(), pos.getZ());
    }

    /** Whether the den's family is a frost one: its den drawn in frost moss with its nest (0.28.6), or a cold place. */
    static boolean frostFamily(ServerLevelAccessor level, BlockPos den) {
        BlockState s = level.getBlockState(den);
        return (s.hasProperty(FROST) && s.getValue(FROST)) || coldDen(level, den);
    }

    /**
     * Whether the ground above (x, z) is cold, which is what makes a den gate's den a frost family's: a pure function of
     * the world's seed, so every chunk that dresses a den's nest agrees on it (DenLairFeature; a biome would not do, as
     * the deep world picks its biomes chunk by chunk). The family's kind also asks its den's biome ({@link #coldDen}),
     * which at a gate's landing is the Fern Rift's.
     */
    public static boolean coldAbove(int x, int z) {
        SurfaceOracle above = DeepWorld.oracle();
        return above != null && above.at(x, z).cold();
    }

    // ------------------------------------------------------------------------------------------------ the family

    /**
     * The den's guard, set down with the den while its chunk is made (DenLairFeature, 0.17.0), so it is home before
     * anyone comes: on the den's own two by two, or the nearest free floor round it in the den's chunk (the one being
     * made). The den's tile keeps who it is until its first tick, when it goes into the level's registry. The roamers
     * are set down in their own hunting grounds as the caves there are made (0.38.4, MossbackGroundsFeature); a guard
     * that found no room comes out of the den later, as a new family's does.
     */
    public static void settleFamily(WorldGenLevel level, BlockPos den, RandomSource r) {
        if (!(level.getBlockEntity(den) instanceof Tile tile)) return;
        byte kind = frostFamily(level, den) ? MossbackEntity.FROST : MossbackEntity.MOSS;   // one family, one kind
        int cx = SectionPos.blockToSectionCoord(den.getX()), cz = SectionPos.blockToSectionCoord(den.getZ());
        MossbackEntity m = EREntities.MOSSBACK.get().create(level.getLevel());
        if (m == null || !place(level, den, m, r, List.of(), cx, cz)) return;
        m.setDen(den);
        m.finalizeSpawn(level, level.getCurrentDifficultyAt(den), MobSpawnType.STRUCTURE, null, null);
        m.setVariant(kind);
        m.learn(DenRegistry.Role.GUARD, false);
        level.addFreshEntityWithPassengers(m);
        tile.born(List.of(m.getUUID()));
    }

    /** How far apart the points along a den's door lie: about as far as a lizard's crumbs ({@link Breadcrumbs#SPACING}). */
    static final double DOOR_STEP = 10.0;

    /**
     * The doors of the den at (or guessed at) {@code den} out into the Upper Caves, for a lizard with no trail of its own
     * between the den and where it is (0.38.4): its gate's ramp up into the pack's caves, and its link along to the
     * nearest Fern Rift (0.27.4) where it has one. Each is a line of points where one stands, from the den's end to its
     * far end, about {@link #DOOR_STEP} apart: x, y, z of each in turn. None off a den gate.
     */
    static List<int[]> doors(Level level, BlockPos den) {
        Terrain t = DeepWorld.installed() ? DeepWorld.terrain() : null;
        if (t == null || level.dimension() != Level.OVERWORLD) return List.of();
        Plans.Gate g = t.plans.nearestDenGate(den.getX() + 1.0, den.getZ() + 1.0);       // a den lies on its gate's landing
        if (g == null) return List.of();
        List<int[]> out = new ArrayList<>(2);
        // the ramp is a tube about four blocks round its middle line: its floor lies about three under it
        Route.Link r = t.plans.ramp(g);
        double len = Math.hypot(r.x2() - r.x1(), r.z2() - r.z1());
        int n = Math.max(2, (int) Math.ceil(len / DOOR_STEP) + 1);
        int[] ramp = new int[3 * n];
        for (int k = 0; k < n; k++) {
            double u = k / (double) (n - 1);
            ramp[3 * k] = (int) Math.floor(r.x1() + (r.x2() - r.x1()) * u);
            ramp[3 * k + 1] = (int) Math.round(r.y1() + (r.y2() - r.y1()) * u - 3.0);
            ramp[3 * k + 2] = (int) Math.floor(r.z1() + (r.z2() - r.z1()) * u);
        }
        out.add(ramp);
        UpperShapes sh = DeepWorld.shapes();
        int[] link = sh != null ? sh.denLinkWay(g.ux, g.uz, DOOR_STEP) : null;
        if (link != null) out.add(link);
        return out;
    }


    /**
     * Sets {@code m} on the den's own two by two if it is free, else on the nearest free floor round it, clear of the
     * boxes in {@code taken} (a world being made knows none of its entities yet); inside chunk (cx, cz) when that is
     * given (not {@link Integer#MIN_VALUE}).
     */
    private static boolean place(LevelReader level, BlockPos den, MossbackEntity m, RandomSource r, List<AABB> taken, int cx, int cz) {
        for (int i = 0; i < 48; i++) {
            int reach = 1 + i / 8;
            BlockPos c = i == 0 ? den : den.offset(r.nextInt(2 * reach + 1) - reach, r.nextInt(5) - 2, r.nextInt(2 * reach + 1) - reach);
            if (cx != Integer.MIN_VALUE && (SectionPos.blockToSectionCoord(c.getX()) != cx || SectionPos.blockToSectionCoord(c.getX() + 1) != cx
                    || SectionPos.blockToSectionCoord(c.getZ()) != cz || SectionPos.blockToSectionCoord(c.getZ() + 1) != cz)) continue;
            if (!MadeLand.within(level, c.getX() - 1, c.getZ() - 1, c.getX() + 2, c.getZ() + 2)) continue;
            if (ClimbNodeEvaluator.classify(level, c.getX(), c.getY(), c.getZ(), 2, 1, 2) != ClimbNodeEvaluator.FLOOR) continue;
            m.moveTo(c.getX() + 1.0, c.getY() + 0.1, c.getZ() + 1.0, r.nextFloat() * 360.0F, 0.0F);
            if (!level.noCollision(m)) continue;
            AABB box = m.getBoundingBox();
            boolean clear = true;
            for (AABB t : taken) if (t.intersects(box)) { clear = false; break; }
            if (clear) return true;
        }
        return false;
    }

    /**
     * The lizard says it is still about: where it is, and what it should know (its role, its hunting ground, a call
     * home). A roamer set down in its ground before its den was made finds the den here, by its gate, once the den has
     * woken; until then it lives on in its ground and takes what it catches to the gate's landing.
     */
    static void checkIn(MossbackEntity lizard) {
        if (!(lizard.level() instanceof ServerLevel level)) return;
        BlockPos den = lizard.den();
        if (den == null) return;
        DenRegistry reg = DenRegistry.get(level);
        if (lizard.denGuessed()) {
            DenRegistry.Den found = reg.ofGate(lizard.familyGate());
            if (found == null) return;
            lizard.foundDen(found.pos);
            den = found.pos;
            // one family, one kind: where the den's kind is not the one guessed for it (the cold's edge runs between
            // the landing's middle and the den), it takes the den's, unless someone could see it change
            byte kind = frostFamily(level, den) ? MossbackEntity.FROST : MossbackEntity.MOSS;
            if (lizard.variant() != kind && level.getNearestPlayer(lizard, 64.0) == null) lizard.setVariant(kind);
        }
        DenRegistry.Den rec = reg.den(den);
        boolean denGone = MadeLand.at(level, den) && !(level.getBlockEntity(den) instanceof Tile);
        if (rec == null || denGone) {
            // its den is gone (broken, or one of the old plant-cave dens, retired): it roams on alone
            if (denGone) {
                if (rec != null) reg.remove(den);
                lizard.setDen(null);
            }
            return;
        }
        DenRegistry.Member m = rec.member(lizard.getUUID());
        if (m == null) {
            long ground = lizard.ground();
            if (ground != 0 && ownGround(level, den, ground)) {
                // a roamer set down in one of the den's grounds, checking in for the first time: it joins, unless the
                // den has brought out another for its ground meanwhile (it lay unheard of, out of the ticking world)
                if (rec.holder(ground) != null) { lizard.becomeStray(); return; }
                m = rec.join(lizard.getUUID(), lizard.blockPosition(), lizard.nearDen(8.0), ground);
            } else {
                // not of the family (lost, then come back; or from an old world): taken back while the family has room
                if (rec.members.size() >= familySize(level, den)) { lizard.becomeStray(); return; }
                m = rec.join(lizard.getUUID(), lizard.blockPosition(), lizard.nearDen(8.0));
            }
        }
        m.last = lizard.blockPosition();
        m.missing = 0;
        reg.setDirty();
        lizard.learn(m.role, rec.comeHome);
        if (m.role == DenRegistry.Role.ROAMER && lizard.ground() != m.ground) lizard.learnGround(m.ground);
    }

    /** Whether hunting ground {@code id} is one of the den's (its gate's, among the nearest it keeps). */
    private static boolean ownGround(Level level, BlockPos den, long id) {
        for (MossbackGrounds.Ground g : groundsOf(level, den)) if (g.id() == id) return true;
        return false;
    }

    /** It reached the den: if its family was called home, it is the guard now. */
    static void arrivedHome(MossbackEntity lizard) {
        if (!(lizard.level() instanceof ServerLevel level) || lizard.den() == null) return;
        DenRegistry reg = DenRegistry.get(level);
        DenRegistry.Den rec = reg.den(lizard.den());
        if (rec == null) return;
        DenRegistry.Member m = rec.member(lizard.getUUID());
        if (m == null) return;
        // the guard now: its ground is owed a new roamer from the den, a day later
        if (rec.promote(lizard.getUUID(), level.getGameTime()) >= 0) reg.setDirty();
        m.last = lizard.blockPosition();
        m.missing = 0;
        lizard.learn(m.role, rec.comeHome);
    }

    /** Killed: it leaves its family, wherever it died (the record is the level's, so the den need not be loaded). */
    static void lizardDied(MossbackEntity lizard) {
        leave(lizard, DenRegistry.Loss.KILLED);
    }

    /** Taken out of the level without dying (Peaceful, the void, another dimension): it leaves its family too. */
    static void lizardGone(MossbackEntity lizard) {
        leave(lizard, DenRegistry.Loss.REMOVED);
    }

    /** It lost its way home and roams on alone: it leaves its family, and its place is filled a day later. */
    static void lizardStrayed(MossbackEntity lizard) {
        leave(lizard, DenRegistry.Loss.STRAYED);
    }

    private static void leave(MossbackEntity lizard, DenRegistry.Loss why) {
        if (!(lizard.level() instanceof ServerLevel level) || lizard.den() == null) return;
        DenRegistry reg = DenRegistry.get(level);
        DenRegistry.Den rec = reg.den(lizard.den());
        if (rec == null || rec.member(lizard.getUUID()) == null) return;
        rec.gone(lizard.getUUID(), level.getGameTime(), why);
        reg.setDirty();
    }

    /** One line for each member: its role and hunting ground, and where it is or was last seen. */
    static List<String> describeMembers(ServerLevel level, DenRegistry.Den rec) {
        List<String> out = new ArrayList<>();
        for (DenRegistry.Member m : rec.members) {
            String who = m.role.name().toLowerCase(Locale.ROOT) + " " + m.id.toString().substring(0, 8)
                    + (m.ground != 0 ? " of the ground at " + MossbackGrounds.idI(m.ground) + "," + MossbackGrounds.idJ(m.ground) : "");
            Entity e = level.getEntity(m.id);
            if (e instanceof MossbackEntity lz) {
                out.add(String.format(Locale.ROOT, "%s, %.0f blocks from the den at %s: %s", who,
                        Math.sqrt(lz.blockPosition().distSqr(rec.pos)), lz.blockPosition().toShortString(), lz.describe()));
            } else {
                out.add(String.format(Locale.ROOT, "%s, away: last seen at %s, %.0f blocks from the den%s", who, m.last.toShortString(),
                        Math.sqrt(m.last.distSqr(rec.pos)), m.missing > 0 ? ", missing there " + m.missing / 20 + "s" : " (out of reach)"));
            }
        }
        return out;
    }

    // ------------------------------------------------------------------------------------------------ the tile

    public static class Tile extends BlockEntity {
        /** False until its first tick after loading, when it asks whether it lies on a den gate's landing. */
        private boolean checked;
        /** A den saved by 0.6.0 (one lizard, kept in the den itself): taken into the registry on its first tick. */
        private boolean legacy;
        /** The family set down with the den as its chunk was made (guard first): taken into the registry on its first tick. */
        @Nullable private List<UUID> born;
        @Nullable private UUID legacyLizard;
        private long legacyLastSeen, legacyEmptyUntil;

        public Tile(BlockPos pos, BlockState state) {
            super(EREntities.DEN_TILE.get(), pos, state);
        }

        void tick(ServerLevel level) {
            if (!checked) {
                checked = true;
                Plans.Gate gate = gateOf(level, worldPosition);
                if (gate == null) {
                    // not on a den gate's landing: one of the old plant-cave dens. It goes; its lizard roams on as a stray
                    level.removeBlock(worldPosition, false);
                    return;
                }
                // the den's record knows its gate: the roamers set down in its grounds find the den by it
                DenRegistry reg = DenRegistry.get(level);
                reg.setGate(reg.open(worldPosition), Terrain.denKey(gate));
                if (legacy) adoptLegacy(level);
                if (born != null) adoptBorn(level);
            }
            long now = level.getGameTime();
            if (Math.floorMod(now + worldPosition.hashCode(), (long) PASS) != 0) return;
            DenRegistry reg = DenRegistry.get(level);
            DenRegistry.Den rec = reg.open(worldPosition);
            if (lookForFamily(level, rec, now)) reg.setDirty();
            if (watchGrounds(level, rec, now)) reg.setDirty();
            if (bringOut(level, rec, now)) reg.setDirty();
        }

        /** Each member is seen where it is, or missed where it was last seen; missed long enough there, it is lost. */
        private boolean lookForFamily(ServerLevel level, DenRegistry.Den rec, long now) {
            boolean changed = false;
            for (DenRegistry.Member m : new ArrayList<>(rec.members)) {
                Entity e = level.getEntity(m.id);
                if (e instanceof MossbackEntity lz && lz.isAlive()) {
                    if (!worldPosition.equals(lz.den())) rec.gone(m.id, now, DenRegistry.Loss.STRAYED);    // it has left the family
                    else { m.last = lz.blockPosition(); m.missing = 0; }
                    changed = true;
                    continue;
                }
                // where it was is not loaded (or not ticking): it is frozen there, and never counts as lost
                if (!watched(level, m.last)) continue;
                m.missing += PASS;
                changed = true;
                // lost: most likely killed where the den could not hear of it, so the den lies empty as after a death;
                // in Peaceful it was only taken out of the level (Peaceful takes every monster), so it comes back at once
                // once the world is out of Peaceful
                if (m.missing >= LOST_TICKS) rec.gone(m.id, now, level.getDifficulty() == Difficulty.PEACEFUL ? DenRegistry.Loss.REMOVED : DenRegistry.Loss.KILLED);
            }
            return changed;
        }

        /** Whether entities round {@code p} are loaded and ticking: a lizard there would be found, or be walking. */
        private static boolean watched(ServerLevel level, BlockPos p) {
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    if (!level.isPositionEntityTicking(p.offset(dx * 16, 0, dz * 16))) return false;
            return true;
        }

        /**
         * Whether all of hunting ground {@code g}'s reach (as far as its roamer walks, {@link MossbackGrounds#RADIUS}
         * and {@link MossbackGrounds#STRAY_OUT} round its middle) is in the ticking world: a roamer anywhere in it
         * would be walking, and checking in.
         */
        private static boolean watchedWhole(ServerLevel level, MossbackGrounds.Ground g) {
            int r = (int) (MossbackGrounds.RADIUS + MossbackGrounds.STRAY_OUT);
            for (int dx = -r; dx <= r; dx += r)
                for (int dz = -r; dz <= r; dz += r)
                    if (!level.isPositionEntityTicking(new BlockPos(g.x() + dx, 0, g.z() + dz))) return false;
            return true;
        }

        /**
         * Watches the den's hunting grounds that no member holds and none is owed: one whose roamer has not checked in
         * while all its reach was in the ticking world for {@link #CLAIM_TICKS} never had one set down, and the den owes
         * it a roamer now. A roamer of the family with no ground of its own (one of the forayers from before 0.38.4)
         * takes an owed ground before the den brings out a new one for it.
         */
        private boolean watchGrounds(ServerLevel level, DenRegistry.Den rec, long now) {
            List<MossbackGrounds.Ground> grounds = groundsOf(level, worldPosition);
            boolean changed = false;
            for (MossbackGrounds.Ground g : grounds) {
                long id = g.id();
                if (rec.holder(id) != null || rec.vacant.containsKey(id)) continue;
                if (!watchedWhole(level, g)) continue;
                if (rec.unseen.merge(id, PASS, Integer::sum) >= CLAIM_TICKS) {
                    rec.unseen.remove(id);
                    rec.vacant.put(id, now);
                    changed = true;
                }
            }
            for (DenRegistry.Member m : rec.members) {
                if (m.role != DenRegistry.Role.ROAMER || m.ground != 0) continue;
                long owed = rec.vacant.isEmpty() ? 0 : rec.vacant.firstKey();
                if (owed == 0) break;
                rec.take(m, owed);
                changed = true;
            }
            return changed;
        }

        /**
         * Brings out the next lizard the den is owed, one a pass, while the den is in the loaded world and no player is
         * close by or in sight of where it comes out (never in Peaceful): a guard when the family has none (a new family,
         * after the den lay empty; or a day after its guard was lost, when none of its roamers came home to take its
         * place), else a roamer for the first of its grounds owed one, which walks out to it.
         */
        private boolean bringOut(ServerLevel level, DenRegistry.Den rec, long now) {
            if (now < rec.emptyUntil || level.getDifficulty() == Difficulty.PEACEFUL) return false;
            boolean guard = !rec.hasGuard() && (rec.members.isEmpty() || now >= rec.refillAt);
            long ground = guard ? 0 : rec.owedNow(now);
            if (!guard && ground == 0) return false;
            BlockPos home = ground != 0 ? groundHome(ground) : null;
            if (ground != 0 && home == null) {
                rec.vacant.remove(ground);                 // not one of this world's grounds after all
                return true;
            }
            double cx = worldPosition.getX() + 1.0, cy = worldPosition.getY(), cz = worldPosition.getZ() + 1.0;
            if (level.getNearestPlayer(cx, cy, cz, SPAWN_NEAR, p -> !p.isSpectator()) != null) return false;
            MossbackEntity m = EREntities.MOSSBACK.get().create(level);
            if (m == null || !place(level, worldPosition, m, level.random, List.of(), Integer.MIN_VALUE, Integer.MIN_VALUE)) return false;
            if (seen(level, m.position().add(0, m.getBbHeight() / 2.0, 0))) return false;
            m.setDen(worldPosition);
            m.finalizeSpawn(level, level.getCurrentDifficultyAt(worldPosition), MobSpawnType.STRUCTURE, null, null);
            m.setVariant(frostFamily(level, worldPosition) ? MossbackEntity.FROST : MossbackEntity.MOSS);   // one family, one kind
            DenRegistry.Member mem = rec.join(m.getUUID(), m.blockPosition(), true, ground);
            if (mem.ground != 0) m.learnGround(mem.ground);
            m.learn(mem.role, rec.comeHome);
            level.addFreshEntityWithPassengers(m);
            return true;
        }

        /** Whether a player within {@link #SPAWN_SEEN} has a clear line from the eyes to {@code at}. */
        private static boolean seen(ServerLevel level, Vec3 at) {
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator() || p.position().distanceToSqr(at) > SPAWN_SEEN * SPAWN_SEEN) continue;
                if (level.clip(new ClipContext(p.getEyePosition(), at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS)
                    return true;
            }
            return false;
        }

        /** Keeps the family set down with the den as its chunk was made, for its first tick (see {@link #settleFamily}). */
        void born(List<UUID> ids) {
            born = ids.isEmpty() ? null : List.copyOf(ids);
            setChanged();
        }

        /** The family set down with the den: its first member the guard, the rest roamers, all of them out already. */
        private void adoptBorn(ServerLevel level) {
            DenRegistry reg = DenRegistry.get(level);
            if (reg.open(worldPosition).adopt(born, worldPosition)) reg.setDirty();
            born = null;
            setChanged();
        }

        /** A den saved by 0.6.0 that does lie on a gate's landing: its lizard is the first of the family, its guard. */
        private void adoptLegacy(ServerLevel level) {
            DenRegistry reg = DenRegistry.get(level);
            if (reg.den(worldPosition) == null) {
                DenRegistry.Den rec = reg.open(worldPosition);
                rec.emptyUntil = legacyEmptyUntil;
                if (legacyLizard != null) {
                    rec.join(legacyLizard, worldPosition, true);
                    rec.spawned = 1;
                }
                reg.setDirty();
            }
            legacy = false;
            legacyLizard = null;
            setChanged();
        }

        public String describe(ServerLevel level, long now) {
            int size = familySize(level, worldPosition);
            DenRegistry.Den rec = DenRegistry.get(level).den(worldPosition);
            if (!checked && rec == null) return "not woken yet (a family of " + size + ": its guard and a roamer for each of its "
                    + (size - 1) + " hunting grounds)";
            if (rec == null || rec.members.isEmpty()) {
                if (rec != null && now < rec.emptyUntil) return "empty for " + (rec.emptyUntil - now) / 20 + "s more (then a family of " + size + ")";
                return "waiting for a player (a family of " + size + ")";
            }
            int guards = 0, grounded = 0;
            for (DenRegistry.Member m : rec.members) {
                if (m.role == DenRegistry.Role.GUARD) guards++;
                else if (m.ground != 0) grounded++;
            }
            int owedNow = 0;
            for (var e : rec.vacant.entrySet()) if (e.getValue() <= now) owedNow++;
            return String.format(Locale.ROOT, "a family of %d of %d: %s, %d roamer%s (%d in grounds of their own), %d of %d grounds owed a roamer (%d now)%s",
                    rec.members.size(), size, guards > 0 ? "guarded" : "no guard", rec.members.size() - guards,
                    rec.members.size() - guards == 1 ? "" : "s", grounded, rec.vacant.size(), size - 1, owedNow,
                    rec.comeHome ? ", called home" : "");
        }

        /** One line for each member of the den's family (empty when it has none). */
        public List<String> describeMembers(ServerLevel level) {
            DenRegistry.Den rec = DenRegistry.get(level).den(worldPosition);
            return rec == null ? List.of() : MossbackDen.describeMembers(level, rec);
        }

        @Override
        protected void saveAdditional(CompoundTag tag) {
            super.saveAdditional(tag);
            // the family set down with the den, until its first tick takes them into the level's registry
            if (born != null) {
                ListTag ids = new ListTag();
                for (UUID id : born) ids.add(NbtUtils.createUUID(id));
                tag.put("Born", ids);
            }
            // the family is kept in the level's registry; only an old den not yet taken into it keeps its own
            if (legacy) {
                if (legacyLizard != null) tag.putUUID("Lizard", legacyLizard);
                tag.putLong("LastSeen", legacyLastSeen);
                tag.putLong("EmptyUntil", legacyEmptyUntil);
            }
        }

        @Override
        public void load(CompoundTag tag) {
            super.load(tag);
            // 0.6.0 kept its one lizard here: Lizard, LastSeen and EmptyUntil
            legacy = tag.hasUUID("Lizard") || tag.contains("EmptyUntil");
            legacyLizard = tag.hasUUID("Lizard") ? tag.getUUID("Lizard") : null;
            legacyLastSeen = tag.getLong("LastSeen");
            legacyEmptyUntil = tag.getLong("EmptyUntil");
            ListTag ids = tag.getList("Born", Tag.TAG_INT_ARRAY);
            List<UUID> b = new ArrayList<>();
            for (Tag id : ids) b.add(NbtUtils.loadUUID(id));
            born = b.isEmpty() ? null : List.copyOf(b);
        }
    }
}

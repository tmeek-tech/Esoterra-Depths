package com.explorationremix.creature.choir;

import com.explorationremix.block.ChoirLook;
import com.explorationremix.block.ChoirBrazierBlock;
import com.explorationremix.block.KeySocketBlock;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.registry.EREntities;
import com.explorationremix.registry.ERParticles;
import com.explorationremix.registry.ERSounds;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.feature.ChoirArena;
import com.explorationremix.world.terrain.ChoirSites;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Terrain;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SculkShriekerBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SculkShriekerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Everything the Hollow Choir's arena does: taking the three keys, calling the Choir, dressing the bowl as the fight
 * goes on, what the fight's blows do to the world and to the players in it, and putting the arena back afterwards
 * (0.21.9; the remake, 0.26.3).
 *
 * <p>None of it is remembered anywhere. The arena is a pure function of its site ({@link ChoirArena}) and the fight's
 * dressing a pure function of the phase, so a reset is only laying phase 0 again (the pillars its charge smashed
 * included), and nothing has to survive a reload but the three sockets' own blockstates and the Choir itself.
 */
public final class ChoirSummon {
    /** How far from the dais the toll of an idle arena is heard (Taran's pick). */
    public static final int HEARD = 150;
    /** A player in the air is thrown this share as far along the floor, so they land where one who stood would have. */
    static final double AIR_SHARE = 0.6;
    /**
     * How far from the dais a sculk shrieker is struck dumb ({@link #hush}): well past where a fighter still counts as
     * fighting ({@link HollowChoirEntity#KEEP}), the eight blocks a sculk sensor hears them over and the eight more a
     * shrieker hears that sensor over, so no noise made in the fight can reach one that still has its call. It is the
     * distance 0.22.0 was measured at and is kept as a number of its own: the fight drew in to the bowl in 0.22.3, and
     * the hush did not need to draw in with it.
     */
    public static final double HUSH_R = 61;
    /** The Choir's own pale blue for the lines it puts over the hotbar: never aqua, which is cyan. */
    private static final Style PALE = Style.EMPTY.withColor(ChoirLook.GLOW);

    private ChoirSummon() {}

    // --------------------------------------------------------------------------------------------- finding the arena

    /** The arena a block of it belongs to, or null when that block is not part of one. */
    @Nullable
    public static ChoirSites.Site siteAt(Level level, BlockPos pos) {
        Terrain t = DeepWorld.terrain();
        if (t == null || !DeepWorld.installed() || !level.dimension().equals(Level.OVERWORLD)) return null;
        ChoirSites.Site s = t.network.choirSite(t.plans.cellOf(pos.getX()), t.plans.cellOf(pos.getZ()));
        if (s == null) return null;
        if (Math.hypot(pos.getX() + 0.5 - s.x(), pos.getZ() + 0.5 - s.z()) > ChoirSites.RIM_R + ChoirArena.APRON + 2) return null;
        if (Math.abs(pos.getY() - s.rimY()) > ChoirSites.DEPTH + 8) return null;
        return s;
    }

    /** The Choir already fighting in an arena, or null. */
    @Nullable
    public static HollowChoirEntity fighting(Level level, ChoirSites.Site s) {
        for (HollowChoirEntity e : level.getEntitiesOfClass(HollowChoirEntity.class,
                new net.minecraft.world.phys.AABB(s.x() - 48, s.floorY() - 8, s.z() - 48,
                        s.x() + 48, s.rimY() + 32, s.z() + 48)))
            if (e.isAlive()) return e;
        return null;
    }

    /** How many of an arena's three sockets hold a key. */
    public static int filled(Level level, ChoirSites.Site s) {
        int n = 0;
        for (int[] c : ChoirArena.sockets(s)) {
            BlockState st = level.getBlockState(new BlockPos(c[0], (int) s.rimY() + 1, c[1]));
            if (st.is(ERBlocks.KEY_SOCKET.get()) && st.getValue(KeySocketBlock.FILLED)) n++;
        }
        return n;
    }

    // ---------------------------------------------------------------------------------------------- taking the keys

    /** A key has just gone into a socket: say how it stands, and call the Choir once all three are in. */
    public static void keySet(Level level, BlockPos pos, Player player) {
        level.playSound(null, pos, ERSounds.CHOIR_KEY_SET.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
        ChoirSites.Site s = siteAt(level, pos);
        if (s == null || !(level instanceof ServerLevel sl)) return;
        // the first key is already a promise of a fight here, so it is the first key that takes the Warden out of it,
        // and the line over the hotbar says so the once it happens
        boolean hushed = hush(sl, s) > 0;
        int n = filled(level, s);
        if (n < 3) {
            player.displayClientMessage(Component.translatable(hushed ? "message.explorationremix.choir.keys_hush"
                    : "message.explorationremix.choir.keys", n, 3).withStyle(PALE), true);
            return;
        }
        summon(sl, s, player);
    }

    /** Using a filled socket after a lost fight: the Choir comes again and nothing more is spent. */
    public static void relight(Level level, BlockPos pos, Player player) {
        ChoirSites.Site s = siteAt(level, pos);
        if (s == null || !(level instanceof ServerLevel sl)) return;
        if (fighting(level, s) != null) return;
        if (filled(level, s) < 3) {
            player.displayClientMessage(Component.translatable("message.explorationremix.choir.keys",
                    filled(level, s), 3).withStyle(PALE), true);
            return;
        }
        summon(sl, s, player);
    }

    /** Using an empty socket with no key in hand: say what it wants. */
    public static void sayWhatIsWanted(Level level, Player player) {
        if (level.isClientSide) return;
        player.displayClientMessage(Component.translatable("message.explorationremix.choir.need")
                .withStyle(ChatFormatting.GRAY), true);
    }

    /** Calls the Choir into an arena: the braziers blaze, the bowl rings, and it drops out of the dark onto the dais. */
    public static void summon(ServerLevel level, ChoirSites.Site s, @Nullable Player by) {
        if (fighting(level, s) != null) return;
        HollowChoirEntity choir = EREntities.HOLLOW_CHOIR.get().create(level);
        if (choir == null) return;
        hush(level, s);
        dress(level, s, 0);
        // it starts high over the dais and drops out of the dark onto it (HollowChoirEntity.settle places it)
        choir.settle(s, s.ceil(), by);
        choir.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(s.x(), s.floorY(), s.z())),
                MobSpawnType.TRIGGERED, null, null);
        level.addFreshEntity(choir);
        level.playSound(null, s.x(), s.floorY() + 3, s.z(), ERSounds.CHOIR_WAKE.get(), SoundSource.HOSTILE, 2.0F, 1.0F);
        // the bowl rings: circles of its motes out over the whole floor, one inside the next
        for (double r = 3; r < ChoirSites.FLOOR_R; r += 3) ring(level, s, r, (int) (r * 5));
        if (by != null) by.displayClientMessage(Component.translatable("message.explorationremix.choir.woken")
                .withStyle(PALE), true);
    }

    // --------------------------------------------------------------------------------------- keeping the Warden out

    /**
     * Strikes dumb every sculk shrieker round an arena (0.22.0), and says how many it found with their call still in
     * them. A shrieker struck dumb still shrieks at a noise, but it warns nobody, darkens nothing and can never call
     * the Warden: it is what vanilla already does to the shriekers a catalyst grows ({@code can_summon=false}).
     *
     * <p>Why it is needed: the arena stands in the Deep Dark, and vanilla's sculk patches grow sensors and shriekers
     * wherever they like, the rim walk included. The test arena had two shriekers four blocks past its rim with a
     * sensor between them and the bowl, so a fight, which is nothing but noise, would have had the Warden climb out
     * of the floor in the middle of it. The Choir is the fight here and nothing of the Warden's belongs in it.
     *
     * <p>It happens when a key goes into a socket and not before (Taran's card), so the walk to an arena is as
     * dangerous as the rest of the Deep Dark, and the hush is something the keys do. It stays done: the blockstate is
     * the whole record. Only chunks that are loaded are looked at, and the Choir asks again as the fight goes on
     * ({@link HollowChoirEntity}), so a chunk that comes in late is hushed too.
     */
    public static void hush(HollowChoirEntity choir) {
        if (!(choir.level() instanceof ServerLevel sl)) return;
        ChoirSites.Site s = choir.site();
        if (s != null) hush(sl, s);
    }

    public static int hush(ServerLevel level, ChoirSites.Site s) {
        double mx = s.x(), my = s.floorY() + 2, mz = s.z();
        int r = (int) Math.ceil(HUSH_R);
        List<BlockPos> found = new ArrayList<>();
        for (int cx = (int) Math.floor(mx - r) >> 4; cx <= (int) Math.floor(mx + r) >> 4; cx++)
            for (int cz = (int) Math.floor(mz - r) >> 4; cz <= (int) Math.floor(mz + r) >> 4; cz++) {
                // never load or generate a chunk for this: what is not there yet cannot hear the fight either
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (java.util.Map.Entry<BlockPos, BlockEntity> e : chunk.getBlockEntities().entrySet()) {
                    if (!(e.getValue() instanceof SculkShriekerBlockEntity)) continue;
                    BlockPos p = e.getKey();
                    if (p.distToCenterSqr(mx, my, mz) > HUSH_R * HUSH_R) continue;
                    BlockState st = chunk.getBlockState(p);
                    if (st.is(Blocks.SCULK_SHRIEKER) && st.getValue(SculkShriekerBlock.CAN_SUMMON)) found.add(p.immutable());
                }
            }
        for (BlockPos p : found) {
            level.setBlock(p, level.getBlockState(p).setValue(SculkShriekerBlock.CAN_SUMMON, false), 2);
            level.playSound(null, p, SoundEvents.SCULK_BLOCK_SPREAD, SoundSource.BLOCKS, 0.8F, 0.6F);
            motes(level, p.getX() + 0.5, p.getY() + 0.6, p.getZ() + 0.5, 0.6, 14);
        }
        return found.size();
    }

    // -------------------------------------------------------------------------------------------- dressing the bowl

    /**
     * Lays the arena out for a phase: the sculk comes as far out as that phase reaches and the braziers of the rings it
     * has taken go out. Phase 0 is the arena at rest, so a reset is this with 0: that also stands the pillars its charge
     * smashed back up, and clears away any sprout an older Choir left (the remake has none: the fight is a duel).
     */
    public static void dress(HollowChoirEntity choir, int phase) {
        if (!(choir.level() instanceof ServerLevel sl)) return;
        ChoirSites.Site s = choir.site();
        if (s != null) dress(sl, s, phase);
    }

    public static void dress(ServerLevel level, ChoirSites.Site s, int phase) {
        int r = (int) Math.ceil(ChoirSites.RIM_R);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = (int) Math.floor(s.x()) - r; x <= s.x() + r; x++)
            for (int z = (int) Math.floor(s.z()) - r; z <= s.z() + r; z++) {
                int y = ChoirArena.topY(s, x + 0.5, z + 0.5);
                if (y == ChoirArena.NONE) continue;
                if (Math.hypot(x + 0.5 - s.x(), z + 0.5 - s.z()) > ChoirSites.RIM_R) continue;
                p.set(x, y, z);
                BlockState now = level.getBlockState(p);
                // only the arena's own stone is dressed: nothing a player has built is touched
                if (!arenaStone(now)) continue;
                BlockState want = phase <= 0 ? ChoirArena.surface(s, x, z)
                        : ChoirArena.sculkAt(s, x, z, phase) ? Blocks.SCULK.defaultBlockState() : ChoirArena.surface(s, x, z);
                if (!now.is(want.getBlock())) level.setBlock(p, want, 2);
                if (phase <= 0 && level.getBlockState(p.set(x, y + 1, z)).is(ERBlocks.CHOIR_SPROUT.get())) level.removeBlock(p, false);
            }
        // the braziers, outwards in: the seats' ring goes out in phase 2, the floor's in phase 3, and the three on the
        // dais burn to the end, so the bowl closes in on a lit dais rather than on the dark
        int[][] br = ChoirArena.braziers(s);
        for (int i = 0; i < br.length; i++) {
            boolean lit = ChoirArena.brazierLit(i, phase);
            p.set(br[i][0], br[i][2], br[i][1]);
            BlockState st = level.getBlockState(p);
            if (st.is(ERBlocks.CHOIR_BRAZIER.get()) && st.getValue(ChoirBrazierBlock.LIT) != lit)
                level.setBlock(p, st.setValue(ChoirBrazierBlock.LIT, lit), 2);
        }
        // the pillars, stood back up where the charge broke them (into air only: never over a player's blocks)
        if (phase <= 0)
            for (ChoirArena.Stump st : ChoirArena.stumps(s))
                for (int dx = 0; dx < 2; dx++)
                    for (int dz = 0; dz < 2; dz++) {
                        int x = st.x() + dx, z = st.z() + dz;
                        int foot = ChoirArena.topY(s, x + 0.5, z + 0.5);
                        if (foot == ChoirArena.NONE) continue;
                        for (int h = 1; h <= st.height(); h++)
                            if (level.getBlockState(p.set(x, foot + h, z)).isAir())
                                level.setBlock(p, ChoirArena.stumpBlock(h == st.height()), 2);
                    }
    }

    /** The arena's own ground, which the fight may dress and undress: its worked deepslate and the sculk over it. */
    private static boolean arenaStone(BlockState st) {
        return st.is(Blocks.SCULK) || st.is(Blocks.DEEPSLATE_TILES) || st.is(Blocks.CRACKED_DEEPSLATE_TILES)
                || st.is(Blocks.DEEPSLATE_BRICKS) || st.is(Blocks.CRACKED_DEEPSLATE_BRICKS)
                || st.is(Blocks.POLISHED_DEEPSLATE) || st.is(Blocks.CHISELED_DEEPSLATE);
    }

    // -------------------------------------------------------------------------------------------------- the pillars

    /** True when a pillar's foot block still stands (its charge has not smashed it this fight). */
    static boolean standing(Level level, ChoirArena.Stump st, int floorY) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 2; dx++)
            for (int dz = 0; dz < 2; dz++)
                if (!level.getBlockState(p.set(st.x() + dx, floorY + 1, st.z() + dz)).isAir()) return true;
        return false;
    }

    /** The standing pillar whose 2 x 2 (grown by {@code pad} round it) holds the point, or null. */
    @Nullable
    static ChoirArena.Stump stumpAt(HollowChoirEntity choir, double x, double z, double pad) {
        for (ChoirArena.Stump st : choir.stumps()) {
            if (x < st.x() - pad || x > st.x() + 2 + pad || z < st.z() - pad || z > st.z() + 2 + pad) continue;
            if (standing(choir.level(), st, choir.floorY())) return st;
        }
        return null;
    }

    /**
     * Whether its body would stand in a pillar at (x, z) facing {@code yaw}: its length, hips to chest, against each
     * standing pillar. A move that takes it further out of one it already stands in is let through, so it never sticks.
     */
    static boolean pillarsIn(HollowChoirEntity choir, double x, double z, float yaw) {
        double yr = Math.toRadians(yaw), fx = -Math.sin(yr), fz = Math.cos(yr);
        double limit = HollowChoirEntity.GIRTH + 1.0;
        for (ChoirArena.Stump st : choir.stumps()) {
            double cx = st.x() + 1, cz = st.z() + 1;
            double now = spine(cx, cz, x, z, fx, fz);
            if (now >= limit) continue;
            if (now < spine(cx, cz, choir.getX(), choir.getZ(), fx, fz) - 1e-6 && standing(choir.level(), st, choir.floorY()))
                return true;
        }
        return false;
    }

    /** How far a point lies from its spine, laid from (x, z) along (fx, fz). */
    private static double spine(double px, double pz, double x, double z, double fx, double fz) {
        double ax = x - fx * HollowChoirEntity.BACK_REACH, az = z - fz * HollowChoirEntity.BACK_REACH;
        double len = HollowChoirEntity.BACK_REACH + HollowChoirEntity.FRONT_REACH;
        double t = Mth.clamp((px - ax) * fx + (pz - az) * fz, 0, len);
        return Math.hypot(px - (ax + fx * t), pz - (az + fz * t));
    }

    /** Its charge meeting a pillar: the pillar comes down in pieces (it is put back once the fight is over). */
    static void smash(HollowChoirEntity choir, ChoirArena.Stump st) {
        if (!(choir.level() instanceof ServerLevel sl)) return;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 2; dx++)
            for (int dz = 0; dz < 2; dz++)
                for (int h = 1; h <= st.height() + 1; h++) {
                    p.set(st.x() + dx, choir.floorY() + h, st.z() + dz);
                    BlockState b = sl.getBlockState(p);
                    // the Deep Dark's own sculk grows over a stump as the world is made, so whatever of the arena's
                    // stone stands in its 2 x 2 comes down with it: a stump that left its sculk standing still counted
                    // as standing, and every charge into it was a pillar's crack again
                    if (arenaStone(b)) sl.destroyBlock(p, false, choir);
                }
        double cx = st.x() + 1, cz = st.z() + 1;
        sl.playSound(null, cx, choir.floorY() + 2, cz, ERSounds.CHOIR_SMASH.get(), SoundSource.HOSTILE, 1.8F, 1.0F);
        motes(sl, cx, choir.floorY() + 1.5, cz, 2.0, 40);
    }

    // -------------------------------------------------------------------------------------------------- the strikes

    /** What a player's armour leaves of a throw: netherite braces its wearer against a tenth of one a piece. */
    static double unbraced(Player p) {
        return Math.max(0, 1 - p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
    }

    /**
     * Throws a player, at once and to the number: (x, y, z) is what they move at from the next tick, in place of
     * whatever a blow's own knock gave them ({@code was} is how the game had them moving before the blow).
     *
     * <p>A push left for the game to pass on is passed on a tick late. By then the game has run the player a tick on by
     * its own reckoning, through the floor's drag and into whatever stood in the way, and what it sends is what that
     * left: half the push, and none of its lift if there was a brazier to step up on. So this sends the throw itself,
     * the way the game does when one player strikes another, and puts its own reckoning back as it was.
     */
    static void fling(Player p, Vec3 was, double x, double y, double z) {
        p.setDeltaMovement(was);
        p.hurtMarked = false;
        if (!p.isAlive()) return;
        double share = p.onGround() ? 1 : AIR_SHARE;
        Vec3 v = new Vec3(x * share, y, z * share);
        if (p instanceof ServerPlayer sp && sp.connection != null) {
            sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), v));
        } else {
            p.setDeltaMovement(v);
            p.hurtMarked = true;
        }
    }

    /**
     * What stands in a song's way: for each slice of the floor round where it sings, how far out the nearest solid
     * thing stands, or more than any ring runs where the slice is clear. Solid is anything on the floor with a body at
     * least half a block tall: the bowl's pillars, the seats' first riser, whatever a player builds, but not the
     * braziers, which are low enough for a ring to pass over, nor the Choir's own legs. Both sides work this out from
     * the blocks themselves as the first ring leaves, so the gap a player sees in a ring behind a pillar is its gap.
     */
    public static void songWalls(Level level, double cx, int floorY, double cz, float[] out) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int s = 0; s < out.length; s++) {
            double a = ChoirActs.sliceAngle(s), cos = Math.cos(a), sin = Math.sin(a);
            float wall = Float.MAX_VALUE;
            for (double r = ChoirActs.SONG_R0; r <= ChoirActs.SONG_MAX; r += 0.25) {
                p.set(Mth.floor(cx + r * cos), floorY + 1, Mth.floor(cz + r * sin));
                BlockState st = level.getBlockState(p);
                if (st.isAir()) continue;
                VoxelShape shape = st.getCollisionShape(level, p);
                if (shape.isEmpty() || shape.max(Direction.Axis.Y) < 0.5) continue;
                wall = (float) r;
                break;
            }
            out[s] = wall;
        }
    }

    /**
     * One draw of its breath ({@code k} of three): whoever stands in the cone off its mouth, with nothing solid between,
     * is drawn in toward it, harder the further out they are ({@link ChoirActs#tug}). It never hurts, the fall it takes
     * them off the seats included: whoever it lifts off them comes down slowly.
     */
    static void breath(HollowChoirEntity choir, Vec3 mouth, float yaw, int k) {
        if (!(choir.level() instanceof ServerLevel sl)) return;
        double yr = Math.toRadians(yaw), fx = -Math.sin(yr), fz = Math.cos(yr);
        for (Player p : sl.players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            double dx = p.getX() - mouth.x, dz = p.getZ() - mouth.z, d = Math.hypot(dx, dz);
            if (d > ChoirActs.BREATH_RANGE || d < 2.5) continue;
            double cos = (dx * fx + dz * fz) / d;
            if (cos < Math.cos(ChoirActs.BREATH_HALF) || !choir.sees(p, mouth)) continue;
            double pull = ChoirActs.tug(d) * unbraced(p);
            fling(p, p.getDeltaMovement(), -dx / d * pull, ChoirActs.TUG_LIFT, -dz / d * pull);
            if (p.getY() > choir.floorY() + 2.0)
                p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 50, 0, false, false, false));
        }
        if (k == 0) motes(sl, mouth.x, mouth.y - 0.5, mouth.z, 1.0, 10);
    }

    /** The bloom of the last phase: the sculk pulses, and only clean stone (or the air over it) is safe to be on. */
    static void bloom(HollowChoirEntity choir) {
        if (!(choir.level() instanceof ServerLevel sl)) return;
        for (Player p : new ArrayList<>(sl.players())) {
            if (p.isSpectator() || !p.isAlive()) continue;
            double d = Math.hypot(p.getX() - choir.daisX(), p.getZ() - choir.daisZ());
            if (d > ChoirSites.RIM_R) continue;
            BlockPos under = BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ());
            boolean onSculk = sl.getBlockState(under).is(Blocks.SCULK) || sl.getBlockState(under.below()).is(Blocks.SCULK);
            if (!onSculk || p.getY() - (under.getY() + 1) > 0.35) continue;
            choir.hit(p, ChoirActs.BLOOM, null, 0, 0.25, 0);
        }
        motes(sl, choir.daisX(), choir.floorY() + 1.2, choir.daisZ(), ChoirSites.FLOOR_R, 60);
    }

    /** It lands on the dais out of the dark: the weight of it rings through the bowl, and whoever is near is thrown off. */
    static void land(HollowChoirEntity choir) {
        if (!(choir.level() instanceof ServerLevel sl)) return;
        sl.playSound(null, choir.getX(), choir.getY() + 1, choir.getZ(), ERSounds.CHOIR_LAND.get(), SoundSource.HOSTILE, 2.2F, 1.0F);
        for (double r = 2; r < 9; r += 2.2) ring(sl, choir.getX(), choir.getY() + 0.3, choir.getZ(), r, (int) (r * 6));
        for (Player p : sl.players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            double dx = p.getX() - choir.getX(), dz = p.getZ() - choir.getZ(), d = Math.hypot(dx, dz);
            if (d > 7 || p.getY() > choir.getY() + 2) continue;
            d = Math.max(0.3, d);
            double k = unbraced(p) * (1 - d / 9);
            fling(p, p.getDeltaMovement(), dx / d * 1.1 * k, 0.45 * k, dz / d * 1.1 * k);
        }
    }

    /** Cracked through: its bone splits with a flash of its light. */
    static void crackFx(HollowChoirEntity choir) {
        if (!(choir.level() instanceof ServerLevel sl)) return;
        Vec3 c = choir.along(1.2, 0);
        motes(sl, c.x, choir.getY() + 2.4, c.z, 1.8, 46);
    }

    /** It crashes down onto its keel. */
    static void crash(HollowChoirEntity choir) {
        if (!(choir.level() instanceof ServerLevel sl)) return;
        sl.playSound(null, choir.getX(), choir.getY() + 1, choir.getZ(), ERSounds.CHOIR_COLLAPSE.get(), SoundSource.HOSTILE, 1.8F, 1.0F);
        motes(sl, choir.getX(), choir.getY() + 0.2, choir.getZ(), 4.0, 50);
    }

    /** A blade struck down into the stone. */
    static void stabFx(HollowChoirEntity choir, double x, double y, double z) {
        if (!(choir.level() instanceof ServerLevel sl)) return;
        motes(sl, x, y + 0.1, z, ChoirActs.STAB_R, 18);
    }

    /** Its weight come down on the stone. */
    static void slamFx(HollowChoirEntity choir, double x, double y, double z) {
        if (!(choir.level() instanceof ServerLevel sl)) return;
        ring(sl, x, y + 0.2, z, ChoirActs.SLAM_R, 30);
        motes(sl, x, y + 0.1, z, ChoirActs.SLAM_R, 26);
    }

    // ------------------------------------------------------------------------------------------- won, lost, let go

    /** The fight is over: put the arena back, and on a win empty the three sockets so it waits for three new keys. */
    public static void give(HollowChoirEntity choir, boolean won) {
        if (!(choir.level() instanceof ServerLevel sl)) return;
        ChoirSites.Site s = choir.site();
        if (s == null) return;
        dress(sl, s, 0);
        if (!won) return;
        for (int[] c : ChoirArena.sockets(s)) {
            BlockPos p = new BlockPos(c[0], (int) s.rimY() + 1, c[1]);
            BlockState st = sl.getBlockState(p);
            if (st.is(ERBlocks.KEY_SOCKET.get()) && st.getValue(KeySocketBlock.FILLED))
                sl.setBlock(p, st.setValue(KeySocketBlock.FILLED, false), 3);
        }
        sl.playSound(null, s.x(), s.floorY() + 2, s.z(), ERSounds.CHOIR_TOLL_FAR.get(), SoundSource.HOSTILE, 1.6F, 0.9F);
    }

    // ------------------------------------------------------------------------------------------------- the effects

    private static void ring(ServerLevel level, ChoirSites.Site s, double rad, int n) {
        ring(level, s.x(), s.floorY() + 0.6, s.z(), rad, n);
    }

    /** A circle of the Choir's pale motes over the floor. */
    static void ring(ServerLevel level, double x, double y, double z, double rad, int n) {
        for (int i = 0; i < n; i++) {
            double a = i * 2 * Math.PI / n;
            mote(level, x + rad * Math.cos(a), y, z + rad * Math.sin(a), ChoirLook.GLOW_RGB);
        }
    }

    /** A puff of motes round a point. */
    static void motes(ServerLevel level, double x, double y, double z, double rad, int n) {
        for (int i = 0; i < n; i++) {
            double a = level.random.nextDouble() * Math.PI * 2, r = rad * level.random.nextDouble();
            mote(level, x + r * Math.cos(a), y + level.random.nextDouble() * 1.2, z + r * Math.sin(a),
                    level.random.nextInt(4) == 0 ? ChoirLook.BONE_RGB : ChoirLook.GLOW_RGB);
        }
    }

    /**
     * One of the Choir's motes, in its own colour. The mote takes its colour from the three numbers of its speed
     * ({@code CaveParticles.Spore}), and a player's game only reads those as they were sent when the count is 0: with
     * a count it rolls speeds of its own and takes the three numbers for a spread instead. Sent with a count of 1 and
     * a speed of 0, as 0.21.9 did, every mote of the fight arrived black, a block or so off its mark, and could not be
     * seen at all. So each goes alone, with count 0 and speed 1, and lands where it was sent in the colour it was sent.
     */
    private static void mote(ServerLevel level, double x, double y, double z, float[] rgb) {
        level.sendParticles(ERParticles.SPORE.get(), x, y, z, 0, rgb[0], rgb[1], rgb[2], 1.0);
    }
}

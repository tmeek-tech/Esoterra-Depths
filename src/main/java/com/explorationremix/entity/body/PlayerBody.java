package com.explorationremix.entity.body;

import com.explorationremix.config.ERConfig;
import com.explorationremix.registry.EREntities;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;

/**
 * A dead player's body (2026-12-03, Taran: "The player's body should stay until it's looted and after 20 minutes it
 * should become a skeleton. That is, in how it looks, not spawn the mob."). Made where a player dies, holding what they
 * dropped (laid out as their inventory was, {@link BodyLayout}); it lies where its ragdoll came to rest (each game that
 * sees it fall works that out and tells the server, {@link BodyPose}), wears its armour and holds what was in its hands
 * until those are taken out, and turns to bones once it has lain {@code bodies.bonesMinutes} (20). A right click opens
 * it like a chest; a sneak right click puts everything back where it was (armour on); emptied, it crumbles away.
 * <p>
 * It takes no harm (fire, lava, blasts), never despawns, and is drawn on each game by {@code client.body}: the player's
 * own skin and model posed as its ragdoll lies, or a skeleton once it is bones. /kill spills what it holds.
 */
public class PlayerBody extends Entity {
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(PlayerBody.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<String> NAME = SynchedEntityData.defineId(PlayerBody.class, EntityDataSerializers.STRING);
    /** The owner's skin, as their profile gave it: {v: the textures property's value, s: its signature}. */
    private static final EntityDataAccessor<CompoundTag> SKIN = SynchedEntityData.defineId(PlayerBody.class, EntityDataSerializers.COMPOUND_TAG);
    /** How it lies ({@link BodyPose#save}), empty until a game has seen it come to rest. */
    private static final EntityDataAccessor<CompoundTag> POSE = SynchedEntityData.defineId(PlayerBody.class, EntityDataSerializers.COMPOUND_TAG);
    /** The skin's layers it shows (the player's own choice, {@link PlayerModelPart} masks), and {@link #LEFT} if left-handed. */
    private static final EntityDataAccessor<Byte> LOOK = SynchedEntityData.defineId(PlayerBody.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> ARROWS = SynchedEntityData.defineId(PlayerBody.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STINGERS = SynchedEntityData.defineId(PlayerBody.class, EntityDataSerializers.INT);
    /** It has turned to bones. */
    private static final EntityDataAccessor<Boolean> BONES = SynchedEntityData.defineId(PlayerBody.class, EntityDataSerializers.BOOLEAN);
    /** Just made (its first three seconds): a game that sees it now and missed the fall sees it fall. */
    private static final EntityDataAccessor<Boolean> FRESH = SynchedEntityData.defineId(PlayerBody.class, EntityDataSerializers.BOOLEAN);
    /** What it wears and holds, as shown: head, chest, legs, feet, main hand, off hand. */
    @SuppressWarnings("unchecked")
    private static final EntityDataAccessor<ItemStack>[] GEAR = new EntityDataAccessor[6];

    static {
        for (int i = 0; i < GEAR.length; i++) GEAR[i] = SynchedEntityData.defineId(PlayerBody.class, EntityDataSerializers.ITEM_STACK);
    }

    /** {@link #LOOK}'s bit for a left-handed player. */
    public static final int LEFT = 0x80;
    /** The gear shown, by its place in {@link #GEAR}. */
    public static final int G_HEAD = 0, G_CHEST = 1, G_LEGS = 2, G_FEET = 3, G_MAIN = 4, G_OFF = 5;

    /** What a game does with a body (client.ragdoll.PlayerBodies draws it); nothing on a server. */
    public interface ClientSide {
        /** It has come into this game's world. */
        default void added(PlayerBody b) {}

        /** It has left this game's world (looted, or out of sight). */
        default void removed(PlayerBody b) {}

        /** It crumbles away (emptied): it goes in a puff. */
        default void crumbled(PlayerBody b) {}

        ClientSide NONE = new ClientSide() {};
    }

    public static ClientSide client = ClientSide.NONE;

    private final Contents items = new Contents(this);
    /** The hotbar slot that was in the hand. */
    private int held;
    /** The world's time when its owner died. */
    private long died;
    /** Experience kept for whoever loots it (only if {@code bodies.keepXp}). */
    private int xp;
    /** Players looking into it now. */
    private int viewers;
    /** The world's time a pose was last taken from a game (so one game can't flood it). */
    private long poseAt = Long.MIN_VALUE;
    /** In a game: the box round where its ragdoll lies (what the crosshair finds), or null for its own. */
    @Nullable public AABB clientBox;

    public PlayerBody(EntityType<? extends PlayerBody> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(OWNER, Optional.empty());
        entityData.define(NAME, "");
        entityData.define(SKIN, new CompoundTag());
        entityData.define(POSE, new CompoundTag());
        entityData.define(LOOK, (byte) 0x7E);
        entityData.define(ARROWS, 0);
        entityData.define(STINGERS, 0);
        entityData.define(BONES, false);
        entityData.define(FRESH, false);
        for (EntityDataAccessor<ItemStack> g : GEAR) entityData.define(g, ItemStack.EMPTY);
    }

    // ------------------------------------------------------------------------------------------------ made at a death

    /**
     * A body for {@code p}, who has just died, where they died and facing as they faced (not yet in the world, and
     * holding nothing yet: {@link #take}).
     */
    public static PlayerBody of(ServerPlayer p) {
        PlayerBody b = new PlayerBody(EREntities.PLAYER_BODY.get(), p.level());
        b.moveTo(p.getX(), p.getY(), p.getZ(), p.yBodyRot, 0.0F);
        b.died = p.level().getGameTime();
        b.dressAs(p, false);
        b.held = p.getInventory().selected;
        return b;
    }

    /**
     * Looks as {@code p} looked: their name, skin, skin layers and hand, the arrows in them; and in a game, for a body
     * made there ({@code gear}), what they wore and held as last seen.
     */
    public void dressAs(Player p, boolean gear) {
        GameProfile gp = p.getGameProfile();
        entityData.set(OWNER, Optional.of(p.getUUID()));
        entityData.set(NAME, gp.getName() == null ? "" : gp.getName());
        CompoundTag skin = new CompoundTag();
        for (Property t : gp.getProperties().get("textures")) {
            skin.putString("v", t.getValue());
            if (t.hasSignature()) skin.putString("s", t.getSignature());
            break;
        }
        entityData.set(SKIN, skin);
        int look = 0;
        for (PlayerModelPart part : PlayerModelPart.values()) if (part != PlayerModelPart.CAPE && p.isModelPartShown(part)) look |= part.getMask();
        if (p.getMainArm() == HumanoidArm.LEFT) look |= LEFT;
        entityData.set(LOOK, (byte) look);
        entityData.set(ARROWS, p.getArrowCount());
        entityData.set(STINGERS, p.getStingerCount());
        entityData.set(FRESH, true);
        if (gear) {
            entityData.set(GEAR[G_HEAD], p.getItemBySlot(EquipmentSlot.HEAD).copy());
            entityData.set(GEAR[G_CHEST], p.getItemBySlot(EquipmentSlot.CHEST).copy());
            entityData.set(GEAR[G_LEGS], p.getItemBySlot(EquipmentSlot.LEGS).copy());
            entityData.set(GEAR[G_FEET], p.getItemBySlot(EquipmentSlot.FEET).copy());
            entityData.set(GEAR[G_MAIN], p.getMainHandItem().copy());
            entityData.set(GEAR[G_OFF], p.getOffhandItem().copy());
        }
    }

    /** Takes {@code stack} into its slot for things from inventory slot {@code home} (-1: none), or the first free; false if full. */
    public boolean take(ItemStack stack, int home) {
        if (stack.isEmpty()) return true;
        int slot = BodyLayout.slotOf(home);
        if (slot < 0 || !items.getItem(slot).isEmpty()) {
            slot = -1;
            for (int e : BodyLayout.EXTRAS)
                if (items.getItem(e).isEmpty()) {
                    slot = e;
                    break;
                }
            if (slot < 0)
                for (int i = 0; i < BodyLayout.SIZE; i++)
                    if (items.getItem(i).isEmpty()) {
                        slot = i;
                        break;
                    }
        }
        if (slot < 0) return false;
        items.setItem(slot, stack);
        return true;
    }

    public void keepXp(int xp) { this.xp = Math.max(0, xp); }

    // ------------------------------------------------------------------------------------------------ what it is

    @Nullable
    public UUID owner() { return entityData.get(OWNER).orElse(null); }

    public String ownerName() { return entityData.get(NAME); }

    /** The owner's skin's textures property: its value and signature (empty if none was given). */
    public String skinValue() { return entityData.get(SKIN).getString("v"); }

    public String skinSignature() { return entityData.get(SKIN).getString("s"); }

    public int look() { return entityData.get(LOOK) & 0xFF; }

    public int arrows() { return entityData.get(ARROWS); }

    public int stingers() { return entityData.get(STINGERS); }

    public boolean bones() { return entityData.get(BONES); }

    public boolean fresh() { return entityData.get(FRESH); }

    /** How it lies, from {@link #poseFrom()}, or null if no game has said yet. */
    @Nullable
    public BodyPose pose() { return BodyPose.load(entityData.get(POSE)); }

    /** Where its pose is measured from (its place when it was told how it lies), or its place now if it was not told that. */
    public Vec3 poseFrom() {
        CompoundTag t = entityData.get(POSE);
        return t.contains("x", Tag.TAG_DOUBLE) ? new Vec3(t.getDouble("x"), t.getDouble("y"), t.getDouble("z")) : position();
    }

    /** The entity data its pose is kept in (a game sees a new pose when this changes). */
    public static EntityDataAccessor<CompoundTag> poseData() { return POSE; }

    /** What it shows in its place in {@link #GEAR} ({@link #G_HEAD} ...). */
    public ItemStack gear(int i) { return entityData.get(GEAR[i]); }

    public boolean isEmpty() { return items.isEmpty(); }

    // ------------------------------------------------------------------------------------------------ ticks

    @Override
    public void tick() {
        // nothing moves it: it lies where its ragdoll came to rest ({@link #rest})
        if (level().isClientSide) return;
        if (tickCount >= 60 && entityData.get(FRESH)) entityData.set(FRESH, false);
        if (!entityData.get(BONES) && level().getGameTime() - died >= bonesTicks()) entityData.set(BONES, true);
    }

    private static long bonesTicks() {
        try {
            return Math.round(ERConfig.INSTANCE.bodyBonesMinutes.get() * 1200.0);
        } catch (IllegalStateException notLoaded) {
            return 24000L;
        }
    }

    /**
     * A game has seen it come to rest: its six pieces' places ({@code at}, the world's, x y z each) and turns ({@code q},
     * x y z w each). The body moves to its middle piece, and keeps the pose from there; one that can't be how it lies
     * (not finite, pieces strewn apart, far from where it was) is not believed.
     */
    void rest(double[] at, float[] q) {
        if (isRemoved() || at.length != BodyPose.PIECES.length * 3 || q.length != BodyPose.PIECES.length * 4) return;
        long now = level().getGameTime();
        if (now - poseAt < 10) return;
        for (double d : at) if (!Double.isFinite(d)) return;
        double tx = at[0], ty = at[1], tz = at[2];
        double dx = tx - getX(), dy = ty - getY(), dz = tz - getZ();
        // a little aside, or down a long fall (killed mid-air over a drop)
        if (dx * dx + dz * dz > 10.0 * 10.0 || dy > 4.0 || dy < -96.0) return;
        if (!level().hasChunkAt(BlockPos.containing(tx, ty, tz))) return;
        double nx = tx, ny = ty - 0.25, nz = tz;
        float[] v = new float[BodyPose.PIECES.length * BodyPose.PER];
        for (int i = 0; i < BodyPose.PIECES.length; i++) {
            int o = i * BodyPose.PER;
            v[o] = (float) (at[i * 3] - nx);
            v[o + 1] = (float) (at[i * 3 + 1] - ny);
            v[o + 2] = (float) (at[i * 3 + 2] - nz);
            for (int k = 0; k < 4; k++) v[o + 3 + k] = q[i * 4 + k];
        }
        BodyPose pose = BodyPose.checked(v);
        if (pose == null) return;
        poseAt = now;
        setPos(nx, ny, nz);
        CompoundTag t = pose.save();
        // where the pose is measured from, kept with it: a game may hear of the pose before it hears of the move
        t.putDouble("x", nx);
        t.putDouble("y", ny);
        t.putDouble("z", nz);
        entityData.set(POSE, t);
    }

    // ------------------------------------------------------------------------------------------------ looting

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || isRemoved()) return InteractionResult.PASS;
        if (!mayLoot(sp)) {
            sp.displayClientMessage(Component.translatable("explorationremix.body.not_yours", ownerName()), true);
            return InteractionResult.CONSUME;
        }
        giveXp(sp);
        if (isEmpty()) {
            // nothing in it (keep inventory, or all taken): a right click clears it
            crumble();
            return InteractionResult.CONSUME;
        }
        if (sp.isSecondaryUseActive()) {
            takeAll(sp);
            if (isEmpty() && viewers <= 0) crumble();
            return InteractionResult.CONSUME;
        }
        sp.openMenu(new SimpleMenuProvider((id, inv, p) -> new BodyMenu(id, inv, items), getName()));
        return InteractionResult.CONSUME;
    }

    /** Whether {@code p} may look into it ({@code bodies.whoLoots}): anyone, or only its owner (and operators). */
    boolean mayLoot(ServerPlayer p) {
        ERConfig.BodyLooters who;
        try {
            who = ERConfig.INSTANCE.bodyLooters.get();
        } catch (IllegalStateException notLoaded) {
            who = ERConfig.BodyLooters.ANYONE;
        }
        return who == ERConfig.BodyLooters.ANYONE || p.getUUID().equals(owner()) || p.hasPermissions(2);
    }

    private void giveXp(ServerPlayer p) {
        if (xp <= 0) return;
        p.giveExperiencePoints(xp);
        xp = 0;
    }

    /**
     * A sneak right click: everything back in the slot it came from where that is free (armour back on, the hotbar as it
     * was), the rest anywhere it fits; what doesn't fit stays.
     */
    void takeAll(ServerPlayer p) {
        Inventory inv = p.getInventory();
        boolean armour = false, any = false;
        for (int slot = 0; slot < BodyLayout.SIZE; slot++) {
            ItemStack s = items.getItem(slot);
            if (s.isEmpty()) continue;
            int home = BodyLayout.home(slot);
            if (home < 0 || home >= inv.getContainerSize() || !inv.getItem(home).isEmpty()) continue;
            if (home >= 36 && home <= 39 && !s.canEquip(EquipmentSlot.byTypeAndIndex(EquipmentSlot.Type.ARMOR, home - 36), p)) continue;
            inv.setItem(home, s);
            items.setItem(slot, ItemStack.EMPTY);
            armour |= home >= 36 && home <= 39;
            any = true;
        }
        for (int slot = 0; slot < BodyLayout.SIZE; slot++) {
            ItemStack s = items.getItem(slot);
            if (s.isEmpty()) continue;
            int before = s.getCount();
            inv.add(s);
            if (s.getCount() != before) any = true;
            items.setItem(slot, s.isEmpty() ? ItemStack.EMPTY : s);
        }
        if (armour) level().playSound(null, getX(), getY(), getZ(), SoundEvents.ARMOR_EQUIP_GENERIC, SoundSource.PLAYERS, 0.8F, 1.0F);
        if (any) level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.3F, 0.9F);
        inv.setChanged();
    }

    /** Its contents have changed: what it wears and holds is shown as it is now. */
    void changed() {
        boolean show = wearsGear();
        set(G_HEAD, show ? items.getItem(BodyLayout.HEAD) : ItemStack.EMPTY);
        set(G_CHEST, show ? items.getItem(BodyLayout.CHEST) : ItemStack.EMPTY);
        set(G_LEGS, show ? items.getItem(BodyLayout.LEGS) : ItemStack.EMPTY);
        set(G_FEET, show ? items.getItem(BodyLayout.FEET) : ItemStack.EMPTY);
        set(G_MAIN, show ? items.getItem(BodyLayout.held(held)) : ItemStack.EMPTY);
        set(G_OFF, show ? items.getItem(BodyLayout.OFF_HAND) : ItemStack.EMPTY);
    }

    private static boolean wearsGear() {
        try {
            return ERConfig.INSTANCE.bodyWearsGear.get();
        } catch (IllegalStateException notLoaded) {
            return true;
        }
    }

    private void set(int i, ItemStack s) {
        if (!ItemStack.matches(entityData.get(GEAR[i]), s)) entityData.set(GEAR[i], s.copy());
    }

    void opened() { viewers++; }

    /** A player closed it: emptied, it crumbles once no one has it open. */
    void closed() {
        viewers = Math.max(0, viewers - 1);
        if (viewers == 0 && isEmpty() && !isRemoved()) crumble();
    }

    /** Gone in a puff (each game puffs its ragdoll away, as a mob's body puffs). */
    public void crumble() {
        if (isRemoved()) return;
        level().broadcastEntityEvent(this, (byte) 60);
        discard();
    }

    @Override
    public void onAddedToWorld() {
        super.onAddedToWorld();
        if (level().isClientSide) client.added(this);
    }

    @Override
    public void onRemovedFromWorld() {
        super.onRemovedFromWorld();
        if (level().isClientSide) client.removed(this);
    }

    /** It lies where it fell: no portal takes it anywhere. */
    @Override
    public boolean canChangeDimensions() { return false; }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == 60) client.crumbled(this);
        else super.handleEntityEvent(id);
    }

    // ------------------------------------------------------------------------------------------------ an object, not a creature

    @Override
    public boolean isPickable() { return !isRemoved(); }

    /** Arrows pass over it (it lies on the ground; they are meant for whatever stands there). */
    @Override
    public boolean canBeHitByProjectile() { return false; }

    /** Seen from as far as a player is (its box is small and low, so the game would lose it at fifty blocks). */
    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        double far = 96.0 * getViewScale();
        return d < far * far;
    }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public boolean canBeCollidedWith() { return false; }

    @Override
    public boolean isAttackable() { return false; }

    @Override
    public boolean hurt(DamageSource source, float amount) { return false; }

    @Override
    public boolean ignoreExplosion() { return true; }

    @Override
    public boolean isIgnoringBlockTriggers() { return true; }

    @Override
    public boolean shouldShowName() { return false; }

    @Override
    public boolean displayFireAnimation() { return false; }

    /** /kill (or anything else that kills it outright): what it holds spills out where it lies. */
    @Override
    public void kill() {
        if (!level().isClientSide) {
            Containers.dropContents(level(), blockPosition(), items);
            items.clearContent();
        }
        super.kill();
    }

    @Override
    public Component getName() {
        String n = ownerName();
        return n.isEmpty() ? Component.translatable("entity.explorationremix.player_body") : Component.translatable("entity.explorationremix.player_body.named", n);
    }

    @Override
    protected AABB makeBoundingBox() {
        return clientBox != null ? clientBox : super.makeBoundingBox();
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }

    // ------------------------------------------------------------------------------------------------ saved

    @Override
    protected void readAdditionalSaveData(CompoundTag t) {
        if (t.hasUUID("Owner")) entityData.set(OWNER, Optional.of(t.getUUID("Owner")));
        entityData.set(NAME, t.getString("OwnerName"));
        entityData.set(SKIN, t.getCompound("Skin"));
        entityData.set(POSE, t.getCompound("Pose"));
        entityData.set(LOOK, t.contains("Look") ? t.getByte("Look") : (byte) 0x7E);
        entityData.set(ARROWS, t.getInt("Arrows"));
        entityData.set(STINGERS, t.getInt("Stingers"));
        died = t.getLong("Died");
        held = t.getInt("Held");
        xp = t.getInt("Xp");
        items.clearContent();
        ListTag l = t.getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag it = l.getCompound(i);
            int slot = it.getByte("Slot") & 0xFF;
            if (slot < BodyLayout.SIZE) items.setItem(slot, ItemStack.of(it));
        }
        entityData.set(FRESH, false);
        entityData.set(BONES, level().getGameTime() - died >= bonesTicks());
        changed();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag t) {
        UUID o = owner();
        if (o != null) t.putUUID("Owner", o);
        t.putString("OwnerName", ownerName());
        t.put("Skin", entityData.get(SKIN).copy());
        t.put("Pose", entityData.get(POSE).copy());
        t.putByte("Look", entityData.get(LOOK));
        t.putInt("Arrows", arrows());
        t.putInt("Stingers", stingers());
        t.putLong("Died", died);
        t.putInt("Held", held);
        t.putInt("Xp", xp);
        ListTag l = new ListTag();
        for (int i = 0; i < BodyLayout.SIZE; i++) {
            ItemStack s = items.getItem(i);
            if (s.isEmpty()) continue;
            CompoundTag it = new CompoundTag();
            it.putByte("Slot", (byte) i);
            s.save(it);
            l.add(it);
        }
        t.put("Items", l);
    }

    // ------------------------------------------------------------------------------------------------ its contents

    /** What it holds: six rows of nine, told when they change and when a player opens or closes it. */
    static final class Contents extends SimpleContainer {
        private final PlayerBody body;

        Contents(PlayerBody body) {
            super(BodyLayout.SIZE);
            this.body = body;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            if (!body.level().isClientSide) body.changed();
        }

        @Override
        public void startOpen(Player p) { body.opened(); }

        @Override
        public void stopOpen(Player p) { body.closed(); }

        @Override
        public boolean stillValid(Player p) {
            return !body.isRemoved() && p.distanceToSqr(body) < 8.0 * 8.0;
        }
    }
}

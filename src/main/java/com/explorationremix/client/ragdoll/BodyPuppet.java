package com.explorationremix.client.ragdoll;

import com.explorationremix.entity.body.PlayerBody;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * A dead player's body as this game draws it (2026-12-03): a stand-in player, never in the world, with the owner's skin
 * and skin layers, their hand, the armour and things the body still wears and holds, and the arrows in it, drawn by the
 * game's own player renderer and posed by its ragdoll ({@link PlayerBodies}). It has its body's id, so the ragdoll's
 * hooks find it. Its skin comes from the owner's entry in the player list while they are online, else from the skin
 * their body keeps, else the default skin for their id.
 */
final class BodyPuppet extends RemotePlayer {
    final PlayerBody body;

    BodyPuppet(ClientLevel level, PlayerBody body) {
        super(level, profile(body));
        this.body = body;
        setId(body.getId());
        dress();
    }

    private static GameProfile profile(PlayerBody b) {
        UUID id = b.owner();
        return new GameProfile(id != null ? id : UUID.nameUUIDFromBytes(("body" + b.getId()).getBytes()), b.ownerName().isEmpty() ? "body" : b.ownerName());
    }

    /** Wears and holds what its body shows now, and has as many arrows in it. */
    void dress() {
        Inventory inv = getInventory();
        put(inv.armor, 3, body.gear(PlayerBody.G_HEAD));
        put(inv.armor, 2, body.gear(PlayerBody.G_CHEST));
        put(inv.armor, 1, body.gear(PlayerBody.G_LEGS));
        put(inv.armor, 0, body.gear(PlayerBody.G_FEET));
        put(inv.items, inv.selected, body.gear(PlayerBody.G_MAIN));
        put(inv.offhand, 0, body.gear(PlayerBody.G_OFF));
        if (getArrowCount() != body.arrows()) setArrowCount(body.arrows());
        if (getStingerCount() != body.stingers()) setStingerCount(body.stingers());
    }

    private static void put(NonNullList<ItemStack> l, int i, ItemStack s) {
        if (l.get(i) != s) l.set(i, s);
    }

    @Override
    public boolean isSpectator() { return false; }

    @Override
    public boolean isCreative() { return false; }

    @Override
    public boolean isModelPartShown(PlayerModelPart part) {
        // no cape: it would hang from where the body stood, not from its back
        return part != PlayerModelPart.CAPE && (body.look() & part.getMask()) != 0;
    }

    @Override
    public HumanoidArm getMainArm() {
        return (body.look() & PlayerBody.LEFT) != 0 ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
    }

    @Nullable
    @Override
    public ResourceLocation getCloakTextureLocation() { return null; }

    @Override
    public boolean isSkinLoaded() {
        PlayerInfo info = getPlayerInfo();
        if (info != null) return info.isSkinLoaded();
        PlayerBodies.Skin s = PlayerBodies.skin(body);
        return s != null && s.texture != null;
    }

    @Override
    public ResourceLocation getSkinTextureLocation() {
        PlayerInfo info = getPlayerInfo();
        if (info != null) return info.getSkinLocation();
        PlayerBodies.Skin s = PlayerBodies.skin(body);
        if (s != null && s.texture != null) return s.texture;
        return DefaultPlayerSkin.getDefaultSkin(getUUID());
    }

    @Override
    public String getModelName() {
        PlayerInfo info = getPlayerInfo();
        if (info != null) return info.getModelName();
        PlayerBodies.Skin s = PlayerBodies.skin(body);
        if (s != null && s.texture != null) return s.slim ? "slim" : "default";
        return DefaultPlayerSkin.getSkinModelName(getUUID());
    }
}

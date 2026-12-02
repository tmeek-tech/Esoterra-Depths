package com.explorationremix.combat.foes;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Which of vanilla's hostile mobs fight the new way (the card of 27 Nov, built at its recommended answer while it is
 * open: the overworld's that you meet, the illagers too), by their exact type, so a mod's own mob built on a vanilla
 * one is left as its mod made it. Of the Nether's, the ones that fight with a blade (0.34.0, Taran 2026-12-02: "make the
 * overhaul work for Wither Skeletons, Piglin Brutes, Piglins, and Zombie Piglins"); its others and the End's are
 * untouched, magma cubes among them.
 */
public enum FoeKind {
    /** Zombies, husks, zombie villagers and drowned: the lunging slam. */
    ZOMBIE(true, true, false),
    /** Skeletons and strays: they aim ahead, back off, kick, and every shot has a tell. */
    SKELETON(true, true, false),
    /** Spiders: the crouch and pounce, the bite up close, the drop from above. */
    SPIDER(true, false, false),
    /** Cave spiders: the same, quicker. */
    CAVE_SPIDER(true, false, false),
    /** Creepers: a crouch and shudder as they swell, and a rush once lit. */
    CREEPER(false, false, false),
    /** Endermen: they blink behind their quarry, then strike. */
    ENDERMAN(true, false, false),
    /** Witches: they keep their distance, and each throw has a wind-up; a parry sends the bottle back. */
    WITCH(false, false, false),
    /** Slimes: a squash before each slam; only the slam hurts. */
    SLIME(true, false, false),
    /** Pillagers: a tell before each bolt. */
    PILLAGER(false, false, false),
    /** Vindicators: the axe raised overhead before the chop. They already hit hard, so their blows stay as they were. */
    VINDICATOR(false, true, false),
    /**
     * Wither skeletons (0.34.0): as skeletons, their stone swords' cuts, thrusts and guard; every blow of theirs that
     * lands withers, as vanilla's does, through a guard that blocks it too.
     */
    WITHER_SKELETON(true, true, true),
    /** Zombified piglins: as zombies, with their golden swords. */
    ZOMBIFIED_PIGLIN(true, true, true),
    /** Piglins: their golden swords' cuts, thrusts and guard; with a crossbow, a tell before each bolt (the pillagers'). */
    PIGLIN(true, true, true),
    /** Piglin brutes: their golden axes' chops and heave. They already hit hard, so their blows stay as they were. */
    PIGLIN_BRUTE(false, true, true);

    /** Whether its blows are made harder ({@link FoeRules#DAMAGE}). */
    public final boolean harder;
    /** Whether it fights with a sword or an axe it holds (FoeArms, 0.33.4). */
    public final boolean armed;
    /** One of the Nether's (0.34.0): turned on and off in its own list in the settings, so a file written before has them. */
    public final boolean nether;
    /** Its name in the settings. */
    public final String key;

    FoeKind(boolean harder, boolean armed, boolean nether) {
        this.harder = harder;
        this.armed = armed;
        this.nether = nether;
        this.key = name().toLowerCase(Locale.ROOT);
    }

    /** The kind {@code e} is, or null when it fights as vanilla made it. */
    @Nullable
    public static FoeKind of(Entity e) {
        EntityType<?> t = e.getType();
        if (t == EntityType.ZOMBIE || t == EntityType.HUSK || t == EntityType.ZOMBIE_VILLAGER || t == EntityType.DROWNED) return ZOMBIE;
        if (t == EntityType.SKELETON || t == EntityType.STRAY) return SKELETON;
        if (t == EntityType.SPIDER) return SPIDER;
        if (t == EntityType.CAVE_SPIDER) return CAVE_SPIDER;
        if (t == EntityType.CREEPER) return CREEPER;
        if (t == EntityType.ENDERMAN) return ENDERMAN;
        if (t == EntityType.WITCH) return WITCH;
        if (t == EntityType.SLIME) return SLIME;
        if (t == EntityType.PILLAGER) return PILLAGER;
        if (t == EntityType.VINDICATOR) return VINDICATOR;
        if (t == EntityType.WITHER_SKELETON) return WITHER_SKELETON;
        if (t == EntityType.ZOMBIFIED_PIGLIN) return ZOMBIFIED_PIGLIN;
        if (t == EntityType.PIGLIN) return PIGLIN;
        if (t == EntityType.PIGLIN_BRUTE) return PIGLIN_BRUTE;
        return null;
    }

    @Nullable
    public static FoeKind byKey(String key) {
        for (FoeKind k : values()) if (k.key.equals(key)) return k;
        return null;
    }
}

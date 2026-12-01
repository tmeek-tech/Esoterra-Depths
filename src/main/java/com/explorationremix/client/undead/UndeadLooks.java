package com.explorationremix.client.undead;

import com.explorationremix.ExplorationRemix;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/**
 * Which look each zombie and each skeleton wears (Taran, 1 December 2026: "make a few different textures for each").
 * Four each, painted by tools/undead_looks.py on {@link UndeadModels}' shapes: the zombies people the woods took (a
 * woodcutter, a miner, a hooded hunter, a farmer), the skeletons weathered by the woods (sun-bleached, moss-grown, old
 * and cracked, ash-dark). Vanilla's own looks are retired. Each mob wears its own, picked from its UUID: the same every
 * time it is seen and on every player's screen, and a group a mix of them. Husks, strays, drowned and the rest keep
 * vanilla's.
 */
public final class UndeadLooks {
    private UndeadLooks() {}

    /** The looks' names, as tools/undead_looks.py names their textures (textures/entity/undead/zombie_NAME.png). */
    public static final String[] ZOMBIES = {"woodcutter", "miner", "hunter", "farmer"};
    public static final String[] SKELETONS = {"bleached", "mossy", "cracked", "ashen"};

    private static final ResourceLocation[] ZOMBIE_TEXTURES = textures("zombie", ZOMBIES);
    private static final ResourceLocation[] SKELETON_TEXTURES = textures("skeleton", SKELETONS);

    /** Keeps the pick apart from the other things read off a mob's UUID (client.foes.FoeMotion.Traits: its gait). */
    private static final long SALT = 0x6A09E667F3BCC909L;

    public static ResourceLocation zombie(UUID id) {
        return ZOMBIE_TEXTURES[look(id, ZOMBIE_TEXTURES.length)];
    }

    public static ResourceLocation skeleton(UUID id) {
        return SKELETON_TEXTURES[look(id, SKELETON_TEXTURES.length)];
    }

    /** Which of {@code count} looks the mob with this UUID wears (as even a share each as can be). */
    public static int look(UUID id, int count) {
        long z = mix((id.getMostSignificantBits() * 31L + id.getLeastSignificantBits()) ^ SALT);
        return (int) Long.remainderUnsigned(z, count);
    }

    /** SplitMix64's finish: every bit of the UUID stirred into every bit of the pick. */
    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static ResourceLocation[] textures(String kind, String[] names) {
        ResourceLocation[] out = new ResourceLocation[names.length];
        for (int i = 0; i < names.length; i++)
            out[i] = new ResourceLocation(ExplorationRemix.MOD_ID, "textures/entity/undead/" + kind + "_" + names[i] + ".png");
        return out;
    }
}

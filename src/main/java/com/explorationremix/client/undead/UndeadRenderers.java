package com.explorationremix.client.undead;

import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.SkeletonRenderer;
import net.minecraft.client.renderer.entity.ZombieRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Zombie;

/**
 * Vanilla's zombie and skeleton renderers drawing {@link UndeadModels}' shapes in each mob's own look
 * ({@link UndeadLooks}). Armour, held items, a zombie shaking as it drowns and a skeleton as it freezes are vanilla's.
 */
public final class UndeadRenderers {
    private UndeadRenderers() {}

    /** Zombies only: husks and drowned have renderers of their own and keep them. */
    public static final class Zombies extends ZombieRenderer {
        public Zombies(EntityRendererProvider.Context context) {
            super(context, UndeadModels.ZOMBIE, ModelLayers.ZOMBIE_INNER_ARMOR, ModelLayers.ZOMBIE_OUTER_ARMOR);
        }

        @Override
        public ResourceLocation getTextureLocation(Zombie zombie) {
            return UndeadLooks.zombie(zombie.getUUID());
        }
    }

    /** Skeletons only: strays and wither skeletons have renderers of their own and keep them. */
    public static final class Skeletons extends SkeletonRenderer {
        public Skeletons(EntityRendererProvider.Context context) {
            super(context, UndeadModels.SKELETON, ModelLayers.SKELETON_INNER_ARMOR, ModelLayers.SKELETON_OUTER_ARMOR);
        }

        @Override
        public ResourceLocation getTextureLocation(AbstractSkeleton skeleton) {
            return UndeadLooks.skeleton(skeleton.getUUID());
        }
    }
}

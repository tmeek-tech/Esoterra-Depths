package com.explorationremix.client.plating;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.plating.Plating;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Plated armor's icons (0.29.5, Taran 2026-11-30: "make unique overlays for the item textures for each piece of plated
 * armor"): a plated piece, other mods' too, shows its plating's overlay for its kind of piece over its own icon, trims
 * and all, as leather armor shows its second layer. It takes the place of 0.29.0's small drop in the slot's corner.
 *
 * <p>Every piece of armor's icon is wrapped ({@link Plateable}): unplated it is as it was; plated, it resolves to its
 * look with the overlay's quads drawn after its own ({@link Plated}), at the same depth, so the overlay wins. Each piece
 * takes the overlay of the shape that best fits its icon ({@link Plating#ICON_SHAPES}: the fewest of the overlay's
 * pixels past the icon's outline), worked out once as the models are baked, so on vanilla's armor it never shows past
 * the piece's edge.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PlatingIcons {
    private PlatingIcons() {}

    /** The overlays' models (models/item/plating, tools/plating.py), baked with the rest. */
    @SubscribeEvent
    public static void register(ModelEvent.RegisterAdditional event) {
        for (Plating.Kind kind : Plating.Kind.values()) {
            Plating.ICON_SHAPES.forEach((piece, shapes) -> shapes.forEach(shape -> event.register(kind.icon(piece, shape))));
        }
    }

    /** Wraps every piece of armor's icon, with the overlay each plating gives it. */
    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        Map<ResourceLocation, BakedModel> models = event.getModels();
        BakedModel missing = models.get(ModelBakery.MISSING_MODEL_LOCATION);
        for (Item item : ForgeRegistries.ITEMS) {
            if (!(item instanceof ArmorItem armor)) continue;
            ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
            if (id == null) continue;
            ModelResourceLocation key = new ModelResourceLocation(id, "inventory");
            BakedModel icon = models.get(key);
            if (icon == null || icon == missing || icon instanceof Plateable) continue;
            String piece = armor.getType().getName();
            boolean[] outline = outline(icon);
            Map<Plating.Kind, BakedModel> overlays = new EnumMap<>(Plating.Kind.class);
            for (Plating.Kind kind : Plating.Kind.values()) {
                BakedModel best = null;
                int fewest = Integer.MAX_VALUE;
                for (String shape : Plating.ICON_SHAPES.getOrDefault(piece, List.of(""))) {
                    BakedModel overlay = models.get(kind.icon(piece, shape));
                    if (overlay == null || overlay == missing) continue;
                    int past = past(outline(overlay), outline);
                    if (past < fewest) {
                        best = overlay;
                        fewest = past;
                    }
                }
                if (best != null) overlays.put(kind, best);
            }
            if (!overlays.isEmpty()) models.put(key, new Plateable(icon, overlays));
        }
    }

    /**
     * Which of the 16 x 16 pixels of an icon drawn from its textures (item/generated) its layers cover: every pixel any
     * of its quads' textures paints (both of leather armor's layers, say). All of them, if it has no quads to read.
     */
    static boolean[] outline(BakedModel model) {
        boolean[] out = new boolean[256];
        boolean any = false;
        Set<TextureAtlasSprite> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (BakedQuad q : model.getQuads(null, null, RandomSource.create(42L))) {
            TextureAtlasSprite sprite = q.getSprite();
            if (!seen.add(sprite)) continue;
            SpriteContents c = sprite.contents();
            int w = c.width(), h = c.height();
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    if (!c.isTransparent(0, x * w / 16, y * h / 16)) {
                        out[y * 16 + x] = true;
                        any = true;
                    }
                }
            }
        }
        if (!any) Arrays.fill(out, true);
        return out;
    }

    /** How many of an overlay's pixels lie past an icon's outline. */
    static int past(boolean[] overlay, boolean[] outline) {
        int n = 0;
        for (int i = 0; i < overlay.length; i++) if (overlay[i] && !outline[i]) n++;
        return n;
    }

    /** A piece of armor's icon: as it was, and plated, with its plating's overlay over it. */
    static final class Plateable extends BakedModelWrapper<BakedModel> {
        private final Map<Plating.Kind, BakedModel> overlays;
        /** Each look the icon took (its own, or a trim's) with each plating, made as it is first drawn. */
        private final Map<Key, BakedModel> plated = new ConcurrentHashMap<>();
        private final ItemOverrides overrides = new ItemOverrides() {
            @Override
            public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed) {
                // its own overrides first (an armor trim's look), then the plating over whichever look that is
                BakedModel look = originalModel.getOverrides().resolve(originalModel, stack, level, entity, seed);
                Plating.Kind kind = Plating.of(stack);
                BakedModel overlay = kind == null ? null : overlays.get(kind);
                if (look == null || overlay == null) return look;
                return plated.computeIfAbsent(new Key(look, kind), k -> new Plated(look, overlay));
            }
        };

        Plateable(BakedModel icon, Map<Plating.Kind, BakedModel> overlays) {
            super(icon);
            this.overlays = overlays;
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }

        private record Key(BakedModel look, Plating.Kind kind) {}
    }

    /** One look of a piece's icon with a plating's overlay drawn over it, as a second layer is. */
    static final class Plated extends BakedModelWrapper<BakedModel> {
        private final BakedModel overlay;
        /** The last quads joined (the models hand back the same lists every time). */
        private volatile Joined joined;

        Plated(BakedModel look, BakedModel overlay) {
            super(look);
            this.overlay = overlay;
        }

        @Override
        public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand) {
            return join(super.getQuads(state, side, rand), overlay.getQuads(state, side, rand));
        }

        @Override
        public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand,
                                                 @NotNull ModelData data, @Nullable RenderType renderType) {
            return join(super.getQuads(state, side, rand, data, renderType), overlay.getQuads(state, side, rand, data, renderType));
        }

        /** The look's quads, then the overlay's: drawn last at the same depth, the overlay shows over the look. */
        private List<BakedQuad> join(List<BakedQuad> under, List<BakedQuad> over) {
            if (over.isEmpty()) return under;
            Joined j = joined;
            if (j == null || j.under != under || j.over != over) {
                List<BakedQuad> all = new ArrayList<>(under.size() + over.size());
                all.addAll(under);
                all.addAll(over);
                joined = j = new Joined(under, over, Collections.unmodifiableList(all));
            }
            return j.all;
        }

        @Override
        public ItemOverrides getOverrides() {
            return ItemOverrides.EMPTY;                       // already resolved
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
            // the look moves itself into place and is drawn as itself, overlay and all, unless it hands back another model
            BakedModel moved = originalModel.applyTransform(context, pose, leftHand);
            return moved == originalModel ? this : moved;
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            List<BakedModel> passes = originalModel.getRenderPasses(stack, fabulous);
            return passes.size() == 1 && passes.get(0) == originalModel ? List.of(this) : passes;
        }

        private record Joined(List<BakedQuad> under, List<BakedQuad> over, List<BakedQuad> all) {}
    }
}

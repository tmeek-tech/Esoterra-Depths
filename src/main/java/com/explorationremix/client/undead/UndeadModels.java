package com.explorationremix.client.undead;

import com.explorationremix.ExplorationRemix;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;

/**
 * The shapes the zombies' and skeletons' looks are drawn on ({@link UndeadLooks}; the textures are painted by
 * tools/undead_looks.py, whose boxes must match these). Both are vanilla's, with two changes:
 * <ul>
 *   <li>the left arm and leg have faces of their own in the texture (vanilla's mirror the right ones), so a look can
 *       tear one sleeve, bare one foot or break one rib;</li>
 *   <li>an outer layer a little off the body, as a player's skin has (a jacket, sleeves, trouser legs; the hat vanilla
 *       already has): hoods, coats and wraps on a zombie, moss and rags on a skeleton. Each piece hangs on the part it
 *       covers, so it moves with it however the part is posed (vanilla's, or client.foes.FoePoses').</li>
 * </ul>
 * A zombie is laid out as a player's 64 x 64 skin is (its limbs 4 wide); a skeleton as vanilla's with its texture made
 * 64 tall for the left limbs' faces and the outer layer (its limbs 2 wide).
 */
public final class UndeadModels {
    private UndeadModels() {}

    public static final ModelLayerLocation ZOMBIE = new ModelLayerLocation(new ResourceLocation(ExplorationRemix.MOD_ID, "undead_zombie"), "main");
    public static final ModelLayerLocation SKELETON = new ModelLayerLocation(new ResourceLocation(ExplorationRemix.MOD_ID, "undead_skeleton"), "main");

    /** How far the outer layer stands off the body (a player's jacket, sleeves and trouser legs). */
    private static final CubeDeformation OUTER = new CubeDeformation(0.25F);

    public static LayerDefinition zombie() {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F);
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(32, 48).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                PartPose.offset(5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(16, 48).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                PartPose.offset(1.9F, 12.0F, 0.0F));
        outer(root, "body", "jacket", 16, 32, -4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F);
        outer(root, "right_arm", "right_sleeve", 40, 32, -3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F);
        outer(root, "left_arm", "left_sleeve", 48, 48, -1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F);
        outer(root, "right_leg", "right_pants", 0, 32, -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F);
        outer(root, "left_leg", "left_pants", 0, 48, -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F);
        return LayerDefinition.create(mesh, 64, 64);
    }

    public static LayerDefinition skeleton() {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F);
        PartDefinition root = mesh.getRoot();
        // vanilla's thin limbs (SkeletonModel), the left ones on their own faces
        root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(40, 16).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 12.0F, 2.0F),
                PartPose.offset(-5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(48, 16).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 12.0F, 2.0F),
                PartPose.offset(5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 16).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 12.0F, 2.0F),
                PartPose.offset(-2.0F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(8, 16).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 12.0F, 2.0F),
                PartPose.offset(2.0F, 12.0F, 0.0F));
        outer(root, "body", "jacket", 16, 32, -4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F);
        outer(root, "right_arm", "right_sleeve", 40, 32, -1.0F, -2.0F, -1.0F, 2.0F, 12.0F, 2.0F);
        outer(root, "left_arm", "left_sleeve", 48, 32, -1.0F, -2.0F, -1.0F, 2.0F, 12.0F, 2.0F);
        outer(root, "right_leg", "right_pants", 0, 32, -1.0F, 0.0F, -1.0F, 2.0F, 12.0F, 2.0F);
        outer(root, "left_leg", "left_pants", 8, 32, -1.0F, 0.0F, -1.0F, 2.0F, 12.0F, 2.0F);
        return LayerDefinition.create(mesh, 64, 64);
    }

    /** The outer layer's piece over a part: its box grown a little, hung on the part (so posed with it). */
    private static void outer(PartDefinition root, String part, String name, int u, int v, float x, float y, float z, float w, float h, float d) {
        root.getChild(part).addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d, OUTER), PartPose.ZERO);
    }
}

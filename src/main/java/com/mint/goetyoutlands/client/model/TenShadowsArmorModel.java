package com.mint.goetyoutlands.client.model;

import com.mint.goetyoutlands.goety_outlands;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.List;

@OnlyIn(Dist.CLIENT)
public final class TenShadowsArmorModel {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(goety_outlands.MOD_ID, "ten_shadows_armor");

    private TenShadowsArmorModel() {}

    public static ModelLayerLocation layer(ArmorItem.Type type) { return new ModelLayerLocation(ID, type.getName()); }

    public static LayerDefinition createLayer(ArmorItem.Type type) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // HumanoidModel expects all seven pose anchors, but only this slot should contain geometry.
        for (String name : List.of("head", "hat", "body", "right_arm", "left_arm", "right_leg", "left_leg")) {
            root.addOrReplaceChild(name, CubeListBuilder.create(), PartPose.ZERO);
        }
        switch (type) {
            case HELMET -> helmet(root);
            case CHESTPLATE -> chestplate(root);
            case LEGGINGS -> leggings(root);
            case BOOTS -> boots(root);
        }
        return LayerDefinition.create(mesh, 128, 128);
    }

    private static PartPose pose(float x, float y, float z, float rx, float ry, float rz) {
        return PartPose.offsetAndRotation(x, y, z, (float) Math.toRadians(rx), (float) Math.toRadians(ry), (float) Math.toRadians(rz));
    }

    // Geometry and box UVs from ten_shadows_armor.bbmodel. Attach limbs by their converted
    // pivot: Blockbench's Java export flips X, so the source limb labels are opposite here.
    private static void helmet(PartDefinition root) {
        // Move only the grille forward. Leave depth between the skin overlay (-4.5),
        // the opaque liner (-4.72), and the grille (-4.95), without enlarging the crown.
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(60, 1).addBox("helm_core", -4, -8, -4.2F, 8, 8, 8, new CubeDeformation(0.55F, 0.55F, 0.75F)), PartPose.ZERO);
        head.addOrReplaceChild("helm_brow", CubeListBuilder.create()
                .texOffs(24, 78).addBox("helm_brow", -4.5F, -0.4F, -1.7F, 9, 2, 3, new CubeDeformation(0.14F)), pose(0, -7.8F, -3.5F, -11, 0, 0));
        head.addOrReplaceChild("helm_crest", CubeListBuilder.create()
                .texOffs(55, 34).addBox("helm_crest", -1, -1.8F, -4.4F, 2, 2, 9, new CubeDeformation(-0.15F)), pose(0, -8.5F, 0, 7, 0, 0));
        head.addOrReplaceChild("helm_nape", CubeListBuilder.create()
                .texOffs(49, 78).addBox("helm_nape", -4.5F, -0.5F, -0.5F, 9, 4, 1, new CubeDeformation(0.08F)), pose(0, -3.5F, 4.2F, 15, 0, 0));
        head.addOrReplaceChild("shadow_void_face", CubeListBuilder.create()
                .texOffs(1, 69).addBox("visor_void_core", -4, -7.5F, -4.72F, 8, 7, 1, new CubeDeformation(0.52F, 1.02F, 0)), PartPose.ZERO);
        PartDefinition adaptationWheelMount = head.addOrReplaceChild("adaptation_wheel_mount", CubeListBuilder.create(), pose(0, -14, 4.6F, -24, 0, 0));
        PartDefinition adaptationWheel = adaptationWheelMount.addOrReplaceChild("adaptation_wheel", CubeListBuilder.create()
                .texOffs(88, 78).addBox("wheel_hub", -1, -1, -1, 2, 2, 2, new CubeDeformation(0.18F))
                .texOffs(1, 89).addBox("spoke_x", -7, -0.5F, -0.5F, 14, 1, 1)
                .texOffs(1, 18).addBox("spoke_z", -0.5F, -0.48F, -7, 1, 1, 14)
                .texOffs(94, 84).addBox("ring_n", -2.5F, -0.5F, -6, 5, 1, 1, new CubeDeformation(0.1F))
                .texOffs(32, 89).addBox("ring_s", -2.5F, -0.5F, 5, 5, 1, 1, new CubeDeformation(0.1F))
                .texOffs(54, 69).addBox("ring_w", 5, -0.5F, -2.5F, 1, 1, 5, new CubeDeformation(0.1F))
                .texOffs(93, 69).addBox("ring_e", -6, -0.5F, -2.5F, 1, 1, 5, new CubeDeformation(0.1F))
                .texOffs(79, 78).addBox("orb_n", -1, -1, -9, 2, 2, 2)
                .texOffs(70, 78).addBox("orb_s", -1, -1, 7, 2, 2, 2)
                .texOffs(97, 78).addBox("orb_w", 7, -1, -1, 2, 2, 2)
                .texOffs(10, 84).addBox("orb_e", -9, -1, -1, 2, 2, 2), PartPose.ZERO);
        adaptationWheel.addOrReplaceChild("wheel_diag_45", CubeListBuilder.create()
                .texOffs(63, 84).addBox("spoke_d1", -7, -0.53F, -0.5F, 14, 1, 1)
                .texOffs(32, 18).addBox("spoke_d2", -0.5F, -0.55F, -7, 1, 1, 14)
                .texOffs(50, 84).addBox("ring_dn", -2.5F, -0.53F, -6, 5, 1, 1, new CubeDeformation(0.1F))
                .texOffs(45, 89).addBox("ring_ds", -2.5F, -0.53F, 5, 5, 1, 1, new CubeDeformation(0.1F))
                .texOffs(80, 69).addBox("ring_dw", 5, -0.53F, -2.5F, 1, 1, 5, new CubeDeformation(0.1F))
                .texOffs(67, 69).addBox("ring_de", -6, -0.53F, -2.5F, 1, 1, 5, new CubeDeformation(0.1F))
                .texOffs(106, 78).addBox("orb_dn", -1, -1, -9, 2, 2, 2)
                .texOffs(115, 78).addBox("orb_ds", -1, -1, 7, 2, 2, 2)
                .texOffs(1, 84).addBox("orb_dw", 7, -1, -1, 2, 2, 2)
                .texOffs(19, 84).addBox("orb_de", -9, -1, -1, 2, 2, 2), pose(0, 0, 0, 0, -45, 0));
    }

    private static void chestplate(PartDefinition root) {
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(18, 1).addBox("torso_core", -4, 0, -2, 8, 12, 4, new CubeDeformation(0.42F))
                .texOffs(85, 58).addBox("waist_belt", -4, 9.8F, -2.6F, 8, 3, 5, new CubeDeformation(0.38F))
                .texOffs(106, 69).addBox("waist_clasp", -2.5F, 8.8F, -4.18F, 5, 5, 1, new CubeDeformation(-0.3F)), PartPose.ZERO);
        body.addOrReplaceChild("chest_upper", CubeListBuilder.create()
                .texOffs(78, 34).addBox("chest_upper", -4.5F, 0, -1, 9, 5, 6, new CubeDeformation(0.18F)), pose(0, 1.5F, -2.5F, -10, 0, 0));
        body.addOrReplaceChild("chest_lower", CubeListBuilder.create()
                .texOffs(58, 58).addBox("chest_lower", -4, -0.5F, -0.7F, 8, 4, 5, new CubeDeformation(0.14F)), pose(0, 6, -2.5F, 10, 0, 0));
        body.addOrReplaceChild("shawl_sash", CubeListBuilder.create()
                .texOffs(37, 69).addBox("shawl_sash", -2.2F, -1.1F, -1.68F, 7, 6, 1, new CubeDeformation(-0.34F)), pose(0, 1.5F, -2.5F, -10, 0, 0));
        body.addOrReplaceChild("collar_back", CubeListBuilder.create()
                .texOffs(1, 78).addBox("collar_back", -5, -4, -0.5F, 10, 4, 1, new CubeDeformation(-0.28F)), pose(0, 2, 3.4F, 18, 0, 0));
        body.addOrReplaceChild("collar_right", CubeListBuilder.create()
                .texOffs(38, 47).addBox("collar_right", -0.5F, -4, -3, 1, 4, 6, new CubeDeformation(-0.28F)), pose(5, 2, 0.2F, 0, 0, -14));
        body.addOrReplaceChild("collar_left", CubeListBuilder.create()
                .texOffs(23, 47).addBox("collar_left", -0.5F, -4, -3, 1, 4, 6, new CubeDeformation(-0.28F)), pose(-5, 2, 0.2F, 0, 0, 14));
        body.addOrReplaceChild("front_tabard", CubeListBuilder.create()
                .texOffs(109, 34).addBox("front_tabard", -2, 0, -0.5F, 4, 10, 1, new CubeDeformation(-0.3F)), pose(0, 11.8F, -3.55F, -15, 0, 0));
        PartDefinition shadowSkirt = body.addOrReplaceChild("shadow_skirt", CubeListBuilder.create(), PartPose.offset(0, 11.8F, 0));
        shadowSkirt.addOrReplaceChild("skirt_front_r", CubeListBuilder.create()
                .texOffs(12, 47).addBox("skirt_front_r", -2, 0.4F, -0.5F, 4, 9, 1, new CubeDeformation(-0.28F)), pose(3.2F, 0, -2.98F, -15, -7, 9));
        shadowSkirt.addOrReplaceChild("skirt_front_l", CubeListBuilder.create()
                .texOffs(1, 47).addBox("skirt_front_l", -2, 0.4F, -0.5F, 4, 9, 1, new CubeDeformation(-0.28F)), pose(-3.2F, 0, -2.98F, -15, 7, -9));
        shadowSkirt.addOrReplaceChild("skirt_side_r", CubeListBuilder.create()
                .texOffs(76, 18).addBox("skirt_side_r", -0.5F, 0.4F, -2.5F, 1, 9, 5, new CubeDeformation(-0.28F)), pose(4.9F, 0, -0.3F, 0, 0, -4));
        shadowSkirt.addOrReplaceChild("skirt_side_l", CubeListBuilder.create()
                .texOffs(63, 18).addBox("skirt_side_l", -0.5F, 0.4F, -2.5F, 1, 9, 5, new CubeDeformation(-0.28F)), pose(-4.9F, 0, -0.3F, 0, 0, 4));
        PartDefinition cape = body.addOrReplaceChild("cape", CubeListBuilder.create()
                .texOffs(28, 34).addBox("cloak_upper", -6, 0, -0.5F, 12, 11, 1, new CubeDeformation(-0.28F)), pose(0, 0.6F, 3.3F, 10, 0, 0));
        cape.addOrReplaceChild("cape_lower", CubeListBuilder.create()
                .texOffs(1, 34).addBox("cloak_lower", -6, -0.15F, -0.5F, 12, 11, 1, new CubeDeformation(-0.28F)), pose(0, 10.65F, -0.02F, 6, 0, 0));
        PartDefinition leftArm = root.addOrReplaceChild("left_arm", CubeListBuilder.create()
                .texOffs(1, 1).addBox("r_arm_core", -1, -2, -2, 4, 12, 4, new CubeDeformation(0.3F))
                .texOffs(24, 58).addBox("r_gauntlet", -1, 4.2F, -2, 4, 6, 4, new CubeDeformation(0.56F)), PartPose.offset(5, 2, 0));
        PartDefinition rightShawl = leftArm.addOrReplaceChild("right_shawl", CubeListBuilder.create(), PartPose.offset(0.2F, -2.2F, 0));
        rightShawl.addOrReplaceChild("r_shawl_cap", CubeListBuilder.create()
                .texOffs(1, 58).addBox("r_shawl_cap", -0.8F, -0.4F, -3, 5, 4, 6, new CubeDeformation(0.14F)), pose(0, 0, 0, 0, 0, 16));
        rightShawl.addOrReplaceChild("r_shawl_drape", CubeListBuilder.create()
                .texOffs(93, 1).addBox("r_shawl_drape", -0.3F, -0.2F, -3.1F, 1, 10, 6, new CubeDeformation(-0.32F)), pose(4, 2.2F, 0, 0, 0, 14));
        PartDefinition rightArm = root.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(43, 1).addBox("l_arm_core", -3, -2, -2, 4, 12, 4, new CubeDeformation(0.3F))
                .texOffs(20, 69).addBox("l_bicep", -3, 0.8F, -2, 4, 3, 4, new CubeDeformation(0.5F))
                .texOffs(41, 58).addBox("l_gauntlet", -3, 4.2F, -2, 4, 6, 4, new CubeDeformation(0.56F)), PartPose.offset(-5, 2, 0));
        PartDefinition leftPauldron = rightArm.addOrReplaceChild("left_pauldron", CubeListBuilder.create(), PartPose.offset(-0.4F, -2, 0));
        leftPauldron.addOrReplaceChild("l_p_haute", CubeListBuilder.create()
                .texOffs(112, 58).addBox("l_p_haute", -1.4F, -3, -2.5F, 2, 3, 5, new CubeDeformation(0.12F)), pose(-0.4F, 0.2F, 0, 0, 0, -18));
        leftPauldron.addOrReplaceChild("l_p_dome", CubeListBuilder.create()
                .texOffs(53, 47).addBox("l_p_dome", -6, -0.6F, -3.1F, 6, 4, 6, new CubeDeformation(0.42F)), pose(0, 0, 0, 0, 0, -18));
    }

    private static void leggings(PartDefinition root) {
        PartDefinition leftLeg = root.addOrReplaceChild("left_leg", CubeListBuilder.create(), PartPose.offset(1.9F, 12, 0));
        leftLeg.addOrReplaceChild("right_legging", CubeListBuilder.create()
                .texOffs(89, 18).addBox("r_leg_core", -2, 0, -2, 4, 10, 4, new CubeDeformation(0.34F)), PartPose.ZERO);
        PartDefinition rightLeg = root.addOrReplaceChild("right_leg", CubeListBuilder.create(), PartPose.offset(-1.9F, 12, 0));
        rightLeg.addOrReplaceChild("left_legging", CubeListBuilder.create()
                .texOffs(106, 18).addBox("l_leg_core", -2, 0, -2, 4, 10, 4, new CubeDeformation(0.34F)), PartPose.ZERO);
    }

    private static void boots(PartDefinition root) {
        PartDefinition leftLeg = root.addOrReplaceChild("left_leg", CubeListBuilder.create(), PartPose.offset(1.9F, 12, 0));
        leftLeg.addOrReplaceChild("right_boot", CubeListBuilder.create()
                .texOffs(78, 47).addBox("r_boot", -2, 6, -2, 4, 6, 4, new CubeDeformation(0.54F))
                .texOffs(28, 84).addBox("r_sabaton", -2, 10, -3.4F, 4, 2, 1, new CubeDeformation(0.14F)), PartPose.ZERO);
        PartDefinition rightLeg = root.addOrReplaceChild("right_leg", CubeListBuilder.create(), PartPose.offset(-1.9F, 12, 0));
        rightLeg.addOrReplaceChild("left_boot", CubeListBuilder.create()
                .texOffs(95, 47).addBox("l_boot", -2, 6, -2, 4, 6, 4, new CubeDeformation(0.54F))
                .texOffs(39, 84).addBox("l_sabaton", -2, 10, -3.4F, 4, 2, 1, new CubeDeformation(0.14F)), PartPose.ZERO);
    }
}

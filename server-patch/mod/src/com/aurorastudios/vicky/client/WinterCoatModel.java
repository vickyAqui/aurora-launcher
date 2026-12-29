package com.aurorastudios.vicky.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.world.entity.LivingEntity;

/** Casaco de Inverno (bbmodel da Ivy) - modelo INTEIRO, sem recortes. */
public class WinterCoatModel extends HumanoidModel<LivingEntity> {
    public WinterCoatModel(ModelPart root) { super(root); }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.m_171576_();

        PartDefinition head = root.m_171599_("head", CubeListBuilder.m_171558_(), PartPose.m_171419_(0.0F, 0.0F, 0.0F));
        root.m_171599_("hat", CubeListBuilder.m_171558_(), PartPose.m_171419_(0.0F, 0.0F, 0.0F));
        PartDefinition body = root.m_171599_("body", CubeListBuilder.m_171558_(), PartPose.m_171419_(0.0F, 0.0F, 0.0F));
        PartDefinition rightArm = root.m_171599_("right_arm", CubeListBuilder.m_171558_(), PartPose.m_171419_(-5.0F, 2.0F, 0.0F));
        PartDefinition leftArm = root.m_171599_("left_arm", CubeListBuilder.m_171558_(), PartPose.m_171419_(5.0F, 2.0F, 0.0F));
        PartDefinition rightLeg = root.m_171599_("right_leg", CubeListBuilder.m_171558_(), PartPose.m_171419_(-1.9F, 12.0F, 0.0F));
        PartDefinition leftLeg = root.m_171599_("left_leg", CubeListBuilder.m_171558_(), PartPose.m_171419_(1.9F, 12.0F, 0.0F));

        head.m_171599_("head_0", CubeListBuilder.m_171558_().m_171514_(0, 0)
                .m_171488_(-4.350F, -8.350F, -4.350F, 8.700F, 8.700F, 8.700F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // head
        head.m_171599_("head_1", CubeListBuilder.m_171558_().m_171514_(32, 0)
                .m_171488_(-4.600F, -8.600F, -4.600F, 9.200F, 9.200F, 9.200F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Chapéu
        head.m_171599_("head_2", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.100F, -2.725F, -3.600F, 2.200F, 5.450F, 7.200F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-4.0F, -3.375F, -0.250F, 0.0F, 0.0F, -0.393F)); // cube
        head.m_171599_("head_3", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.350F, -2.850F, -3.850F, 2.700F, 5.700F, 7.700F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-3.950F, -3.0F, -0.250F, 0.0F, 0.0F, -0.393F)); // cube
        head.m_171599_("head_4", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.100F, -2.475F, -3.600F, 2.200F, 4.950F, 7.200F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-0.832F, -6.376F, -0.137F, 0.0F, 0.262F, -1.571F)); // cube
        head.m_171599_("head_5", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.350F, -2.600F, -3.850F, 2.700F, 5.200F, 7.700F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-1.148F, -6.186F, -0.221F, 0.0F, 0.262F, -1.571F)); // cube
        head.m_171599_("head_6", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.100F, -2.725F, -4.350F, 2.200F, 5.450F, 8.700F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(0.004F, -2.875F, -3.829F, 0.393F, 1.571F, 0.0F)); // cube
        head.m_171599_("head_7", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.350F, -2.850F, -4.600F, 2.700F, 5.700F, 9.200F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(0.004F, -2.500F, -3.779F, 0.393F, 1.571F, 0.0F)); // cube
        head.m_171599_("head_8", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.100F, -1.725F, -4.350F, 2.200F, 3.450F, 8.700F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-0.755F, -4.325F, 3.521F, -1.571F, 0.995F, -1.963F)); // cube
        head.m_171599_("head_9", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.137F, -1.850F, -4.600F, 2.275F, 3.700F, 9.200F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-0.823F, -4.220F, 3.358F, -1.571F, 0.995F, -1.963F)); // cube
        head.m_171599_("head_10", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.350F, -2.850F, -3.850F, 2.700F, 5.700F, 7.700F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(3.950F, -3.0F, -0.250F, 0.0F, 0.0F, 0.393F)); // cube
        head.m_171599_("head_11", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.100F, -2.725F, -3.600F, 2.200F, 5.450F, 7.200F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(4.0F, -3.375F, -0.250F, 0.0F, 0.0F, 0.393F)); // cube
        head.m_171599_("head_12", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.100F, -2.725F, -3.600F, 2.200F, 5.450F, 7.200F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(4.0F, -3.375F, -0.250F, 0.0F, 0.0F, 0.393F)); // cube
        head.m_171599_("head_13", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.350F, -2.850F, -3.850F, 2.700F, 5.700F, 7.700F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(3.950F, -3.0F, -0.250F, 0.0F, 0.0F, 0.393F)); // cube
        head.m_171599_("head_14", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.100F, -2.475F, -3.600F, 2.200F, 4.950F, 7.200F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(0.832F, -6.376F, -0.137F, 0.0F, -0.262F, 1.571F)); // cube
        head.m_171599_("head_15", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.350F, -2.600F, -3.850F, 2.700F, 5.200F, 7.700F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(1.148F, -6.186F, -0.221F, 0.0F, -0.262F, 1.571F)); // cube
        head.m_171599_("head_16", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.350F, -2.850F, -4.600F, 2.700F, 5.700F, 9.200F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-0.004F, -2.500F, -3.779F, 0.393F, -1.571F, 0.0F)); // cube
        head.m_171599_("head_17", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.100F, -2.725F, -4.350F, 2.200F, 5.450F, 8.700F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-0.004F, -2.875F, -3.829F, 0.393F, -1.571F, 0.0F)); // cube
        body.m_171599_("body_0", CubeListBuilder.m_171558_().m_171514_(16, 16)
                .m_171488_(-4.600F, -0.350F, -2.600F, 9.200F, 12.700F, 5.200F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // body
        body.m_171599_("body_1", CubeListBuilder.m_171558_().m_171514_(16, 32)
                .m_171488_(-4.850F, -0.600F, -2.850F, 9.700F, 13.200F, 5.700F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Jaqueta
        rightArm.m_171599_("right_arm_0", CubeListBuilder.m_171558_().m_171514_(40, 16)
                .m_171488_(-1.350F, -2.350F, -2.600F, 3.950F, 12.700F, 4.950F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // right_arm
        rightArm.m_171599_("right_arm_1", CubeListBuilder.m_171558_().m_171514_(41, 32)
                .m_171488_(-1.600F, -2.600F, -2.850F, 4.450F, 13.200F, 5.450F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Manga Direita
        leftArm.m_171599_("left_arm_0", CubeListBuilder.m_171558_().m_171514_(32, 48)
                .m_171488_(-2.600F, -2.350F, -2.600F, 3.950F, 12.700F, 5.200F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // left_arm
        leftArm.m_171599_("left_arm_1", CubeListBuilder.m_171558_().m_171514_(48, 48)
                .m_171488_(-2.850F, -2.600F, -2.850F, 4.450F, 13.200F, 5.700F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Manga Esquerda
        leftLeg.m_171599_("left_leg_0", CubeListBuilder.m_171558_().m_171514_(16, 48)
                .m_171488_(-2.850F, -3.350F, -2.600F, 5.700F, 6.700F, 5.200F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(0.250F, 2.988F, -0.239F, 0.039F, 0.0F, 0.0F)); // left_leg
        leftLeg.m_171599_("left_leg_1", CubeListBuilder.m_171558_().m_171514_(0, 48)
                .m_171488_(-3.100F, -3.475F, -2.850F, 6.200F, 6.950F, 5.700F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(0.250F, 2.864F, -0.234F, 0.039F, 0.0F, 0.0F)); // Perna Esquerda da Calça
        rightLeg.m_171599_("right_leg_0", CubeListBuilder.m_171558_().m_171514_(0, 16)
                .m_171488_(-2.725F, -3.350F, -2.600F, 5.450F, 6.700F, 5.200F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-0.125F, 2.988F, -0.239F, 0.039F, 0.0F, 0.0F)); // right_leg
        rightLeg.m_171599_("right_leg_1", CubeListBuilder.m_171558_().m_171514_(0, 32)
                .m_171488_(-2.975F, -3.475F, -2.850F, 5.950F, 6.950F, 5.700F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-0.125F, 2.864F, -0.234F, 0.039F, 0.0F, 0.0F)); // Perna Direita da Calça

        return LayerDefinition.m_171565_(mesh, 128, 128);
    }
}

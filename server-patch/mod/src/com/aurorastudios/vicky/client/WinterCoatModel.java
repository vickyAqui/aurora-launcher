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

/** Casaco de Inverno (bbmodel da Ivy) - conversão direta do bbmodel, sem ajustes. */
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


        body.m_171599_("body_0", CubeListBuilder.m_171558_().m_171514_(0, 0)
                .m_171488_(-5.0F, -8.75F, -4.5F, 9.75F, 9.25F, 9.25F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // head
        body.m_171599_("body_1", CubeListBuilder.m_171558_().m_171514_(32, 0)
                .m_171488_(-5.0F, -8.75F, -4.5F, 10.25F, 9.75F, 9.75F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Chapéu
        body.m_171599_("body_2", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.75F, -2.5F, -3.5F, 3.25F, 6.0F, 7.75F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-4.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.392699F)); // cube
        body.m_171599_("body_3", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-2.0F, -2.75F, -3.75F, 3.75F, 6.25F, 8.25F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-3.95F, -3.5F, 0.0F, 0.0F, 0.0F, 0.392699F)); // cube
        body.m_171599_("body_4", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.75F, -2.5F, -3.5F, 3.25F, 5.5F, 7.75F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-1.06431F, -7.16994F, 0.0F, 0.0F, 0.0F, 0.392699F)); // cube
        body.m_171599_("body_5", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-2.0F, -2.75F, -3.75F, 3.75F, 5.75F, 8.25F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-1.01431F, -6.66994F, 0.0F, 0.0F, 0.0F, 0.392699F)); // cube
        body.m_171599_("body_6", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.75F, -2.5F, -4.25F, 3.25F, 6.0F, 9.25F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(0.1F, -3.5F, 3.675F, 0.0F, 0.0F, 0.392699F)); // cube
        body.m_171599_("body_7", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-2.0F, -2.75F, -4.5F, 3.75F, 6.25F, 9.75F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(0.15F, -3.0F, 3.675F, 0.0F, 0.0F, 0.392699F)); // cube
        body.m_171599_("body_8", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.75F, -0.5F, -4.25F, 3.25F, 4.0F, 9.25F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(0.1F, -5.725F, -3.675F, 0.0F, 0.0F, 0.392699F)); // cube
        body.m_171599_("body_9", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-2.0F, -1.0F, -4.5F, 3.325F, 4.25F, 9.75F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(0.15F, -5.225F, -3.675F, 0.0F, 0.0F, 0.392699F)); // cube
        body.m_171599_("body_10", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-2.0F, -2.75F, -3.75F, 3.75F, 6.25F, 8.25F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(3.95F, -3.5F, 0.0F, 0.0F, 0.0F, -0.392699F)); // cube
        body.m_171599_("body_11", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.75F, -2.5F, -3.5F, 3.25F, 6.0F, 7.75F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(4.0F, -4.0F, 0.0F, 0.0F, 0.0F, -0.392699F)); // cube
        body.m_171599_("body_12", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.75F, -2.5F, -3.5F, 3.25F, 6.0F, 7.75F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(4.0F, -4.0F, 0.0F, 0.0F, 0.0F, -0.392699F)); // cube
        body.m_171599_("body_13", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-2.0F, -2.75F, -3.75F, 3.75F, 6.25F, 8.25F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(3.95F, -3.5F, 0.0F, 0.0F, 0.0F, -0.392699F)); // cube
        body.m_171599_("body_14", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.75F, -2.5F, -3.5F, 3.25F, 5.5F, 7.75F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(1.06431F, -7.16994F, 0.0F, 0.0F, 0.0F, -0.392699F)); // cube
        body.m_171599_("body_15", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-2.0F, -2.75F, -3.75F, 3.75F, 5.75F, 8.25F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(1.01431F, -6.66994F, 0.0F, 0.0F, 0.0F, -0.392699F)); // cube
        body.m_171599_("body_16", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-2.0F, -2.75F, -4.5F, 3.75F, 6.25F, 9.75F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-0.15F, -3.0F, 3.675F, 0.0F, 0.0F, -0.392699F)); // cube
        body.m_171599_("body_17", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.75F, -2.5F, -4.25F, 3.25F, 6.0F, 9.25F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-0.1F, -3.5F, 3.675F, 0.0F, 0.0F, -0.392699F)); // cube
        body.m_171599_("body_18", CubeListBuilder.m_171558_().m_171514_(16, 16)
                .m_171488_(-4.75F, 0.0F, -2.5F, 9.5F, 12.0F, 5.0F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // body
        body.m_171599_("body_19", CubeListBuilder.m_171558_().m_171514_(16, 32)
                .m_171488_(-4.75F, 0.0F, -2.5F, 10.0F, 12.5F, 5.5F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Jaqueta
        rightArm.m_171599_("right_arm_0", CubeListBuilder.m_171558_().m_171514_(40, 16)
                .m_171488_(-2.0F, -2.5F, -3.0F, 6.0F, 12.5F, 6.0F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // right_arm
        rightArm.m_171599_("right_arm_1", CubeListBuilder.m_171558_().m_171514_(41, 32)
                .m_171488_(-2.0F, -2.5F, -3.25F, 6.5F, 13.0F, 6.5F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Manga Direita
        leftArm.m_171599_("left_arm_0", CubeListBuilder.m_171558_().m_171514_(32, 48)
                .m_171488_(-4.0F, -2.5F, -3.0F, 5.5F, 12.75F, 6.0F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // left_arm
        leftArm.m_171599_("left_arm_1", CubeListBuilder.m_171558_().m_171514_(48, 48)
                .m_171488_(-4.0F, -2.5F, -3.0F, 6.0F, 13.25F, 6.5F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Manga Esquerda
        leftLeg.m_171599_("left_leg_0", CubeListBuilder.m_171558_().m_171514_(16, 48)
                .m_171488_(-2.75F, 0.0F, -2.85F, 6.0F, 6.0F, 5.0F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // left_leg
        leftLeg.m_171599_("left_leg_1", CubeListBuilder.m_171558_().m_171514_(0, 48)
                .m_171488_(-2.75F, 0.0F, -2.85F, 6.5F, 6.25F, 5.5F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Perna Esquerda da Calça
        rightLeg.m_171599_("right_leg_0", CubeListBuilder.m_171558_().m_171514_(0, 16)
                .m_171488_(-3.0F, 0.0F, -2.85F, 5.75F, 6.0F, 5.0F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // right_leg
        rightLeg.m_171599_("right_leg_1", CubeListBuilder.m_171558_().m_171514_(0, 32)
                .m_171488_(-3.0F, 0.0F, -2.85F, 6.25F, 6.25F, 5.5F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Perna Direita da Calça

        return LayerDefinition.m_171565_(mesh, 128, 128);
    }
}

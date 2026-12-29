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

/** Casaco de Inverno (bbmodel da Ivy) - conversão direta, sem alterar eixos. */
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
                .m_171488_(-4.35F, -8.35F, -4.35F, 8.7F, 8.7F, 8.7F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // head
        body.m_171599_("body_1", CubeListBuilder.m_171558_().m_171514_(32, 0)
                .m_171488_(-4.35F, -8.35F, -4.35F, 9.2F, 9.2F, 9.2F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Chapéu
        body.m_171599_("body_2", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.1F, -2.1F, -3.35F, 2.2F, 5.45F, 7.2F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-4.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.392699F)); // cube
        body.m_171599_("body_3", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.35F, -2.35F, -3.6F, 2.7F, 5.7F, 7.7F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-3.95F, -3.5F, 0.0F, 0.0F, 0.0F, 0.392699F)); // cube
        body.m_171599_("body_4", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.1F, -2.1F, -3.35F, 2.2F, 4.95F, 7.2F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-1.06431F, -7.16994F, 0.0F, 0.0F, 0.0F, 0.392699F)); // cube
        body.m_171599_("body_5", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.35F, -2.35F, -3.6F, 2.7F, 5.2F, 7.7F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-1.01431F, -6.66994F, 0.0F, 0.0F, 0.0F, 0.392699F)); // cube
        body.m_171599_("body_6", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.1F, -2.1F, -4.1F, 2.2F, 5.45F, 8.7F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(0.1F, -3.5F, 3.675F, 0.0F, 0.0F, 0.392699F)); // cube
        body.m_171599_("body_7", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.35F, -2.35F, -4.35F, 2.7F, 5.7F, 9.2F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(0.15F, -3.0F, 3.675F, 0.0F, 0.0F, 0.392699F)); // cube
        body.m_171599_("body_8", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.1F, -0.1F, -4.1F, 2.2F, 3.45F, 8.7F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(0.1F, -5.725F, -3.675F, 0.0F, 0.0F, 0.392699F)); // cube
        body.m_171599_("body_9", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.35F, -0.6F, -4.35F, 2.275F, 3.7F, 9.2F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(0.15F, -5.225F, -3.675F, 0.0F, 0.0F, 0.392699F)); // cube
        body.m_171599_("body_10", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.35F, -2.35F, -3.6F, 2.7F, 5.7F, 7.7F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(3.95F, -3.5F, 0.0F, 0.0F, 0.0F, -0.392699F)); // cube
        body.m_171599_("body_11", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.1F, -2.1F, -3.35F, 2.2F, 5.45F, 7.2F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(4.0F, -4.0F, 0.0F, 0.0F, 0.0F, -0.392699F)); // cube
        body.m_171599_("body_12", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.1F, -2.1F, -3.35F, 2.2F, 5.45F, 7.2F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(4.0F, -4.0F, 0.0F, 0.0F, 0.0F, -0.392699F)); // cube
        body.m_171599_("body_13", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.35F, -2.35F, -3.6F, 2.7F, 5.7F, 7.7F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(3.95F, -3.5F, 0.0F, 0.0F, 0.0F, -0.392699F)); // cube
        body.m_171599_("body_14", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.1F, -2.1F, -3.35F, 2.2F, 4.95F, 7.2F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(1.06431F, -7.16994F, 0.0F, 0.0F, 0.0F, -0.392699F)); // cube
        body.m_171599_("body_15", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.35F, -2.35F, -3.6F, 2.7F, 5.2F, 7.7F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(1.01431F, -6.66994F, 0.0F, 0.0F, 0.0F, -0.392699F)); // cube
        body.m_171599_("body_16", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.35F, -2.35F, -4.35F, 2.7F, 5.7F, 9.2F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-0.15F, -3.0F, 3.675F, 0.0F, 0.0F, -0.392699F)); // cube
        body.m_171599_("body_17", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-1.1F, -2.1F, -4.1F, 2.2F, 5.45F, 8.7F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-0.1F, -3.5F, 3.675F, 0.0F, 0.0F, -0.392699F)); // cube
        body.m_171599_("body_18", CubeListBuilder.m_171558_().m_171514_(16, 16)
                .m_171488_(-4.6F, -0.35F, -2.6F, 9.2F, 12.7F, 5.2F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // body
        body.m_171599_("body_19", CubeListBuilder.m_171558_().m_171514_(16, 32)
                .m_171488_(-4.6F, -0.35F, -2.6F, 9.7F, 13.2F, 5.7F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Jaqueta
        rightArm.m_171599_("right_arm_0", CubeListBuilder.m_171558_().m_171514_(40, 16)
                .m_171488_(-1.35F, -2.35F, -2.35F, 3.95F, 12.7F, 4.95F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // right_arm
        rightArm.m_171599_("right_arm_1", CubeListBuilder.m_171558_().m_171514_(41, 32)
                .m_171488_(-1.35F, -2.35F, -2.35F, 4.45F, 13.2F, 5.45F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Manga Direita
        leftArm.m_171599_("left_arm_0", CubeListBuilder.m_171558_().m_171514_(32, 48)
                .m_171488_(-2.6F, -2.35F, -2.6F, 3.95F, 12.7F, 5.2F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // left_arm
        leftArm.m_171599_("left_arm_1", CubeListBuilder.m_171558_().m_171514_(48, 48)
                .m_171488_(-2.6F, -2.35F, -2.6F, 4.45F, 13.2F, 5.7F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Manga Esquerda
        leftLeg.m_171599_("left_leg_0", CubeListBuilder.m_171558_().m_171514_(16, 48)
                .m_171488_(-2.6F, -0.35F, -2.95F, 5.7F, 6.7F, 5.2F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // left_leg
        leftLeg.m_171599_("left_leg_1", CubeListBuilder.m_171558_().m_171514_(0, 48)
                .m_171488_(-2.6F, -0.35F, -2.95F, 6.2F, 6.95F, 5.7F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Perna Esquerda da Calça
        rightLeg.m_171599_("right_leg_0", CubeListBuilder.m_171558_().m_171514_(0, 16)
                .m_171488_(-2.85F, -0.35F, -2.95F, 5.45F, 6.7F, 5.2F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // right_leg
        rightLeg.m_171599_("right_leg_1", CubeListBuilder.m_171558_().m_171514_(0, 32)
                .m_171488_(-2.85F, -0.35F, -2.95F, 5.95F, 6.95F, 5.7F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Perna Direita da Calça

        return LayerDefinition.m_171565_(mesh, 128, 128);
    }
}

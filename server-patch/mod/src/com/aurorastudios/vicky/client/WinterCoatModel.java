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

/** Casaco de Inverno (bbmodel da Ivy) - 1 peça (peitoral). */
public class WinterCoatModel extends HumanoidModel<LivingEntity> {
    public WinterCoatModel(ModelPart root) { super(root); }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.m_171576_();

        root.m_171599_("head", CubeListBuilder.m_171558_(), PartPose.m_171419_(0.0F, 0.0F, 0.0F));
        root.m_171599_("hat", CubeListBuilder.m_171558_(), PartPose.m_171419_(0.0F, 0.0F, 0.0F));
        PartDefinition body = root.m_171599_("body", CubeListBuilder.m_171558_(), PartPose.m_171419_(0.0F, 0.0F, 0.0F));
        PartDefinition rightArm = root.m_171599_("right_arm", CubeListBuilder.m_171558_(), PartPose.m_171419_(-5.0F, 2.0F, 0.0F));
        PartDefinition leftArm = root.m_171599_("left_arm", CubeListBuilder.m_171558_(), PartPose.m_171419_(5.0F, 2.0F, 0.0F));
        root.m_171599_("right_leg", CubeListBuilder.m_171558_(), PartPose.m_171419_(-1.9F, 12.0F, 0.0F));
        root.m_171599_("left_leg", CubeListBuilder.m_171558_(), PartPose.m_171419_(1.9F, 12.0F, 0.0F));

        body.m_171599_("body_0", CubeListBuilder.m_171558_().m_171514_(16, 32)
                .m_171488_(-4.850F, -0.600F, -2.850F, 9.700F, 13.200F, 5.700F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Jaqueta
        body.m_171599_("body_1", CubeListBuilder.m_171558_().m_171514_(0, 48)
                .m_171488_(-3.100F, -3.475F, -2.850F, 6.200F, 6.950F, 5.700F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-1.650F, 14.864F, -0.234F, -0.039F, 0.0F, 0.0F)); // Perna Esquerda da Calça
        body.m_171599_("body_2", CubeListBuilder.m_171558_().m_171514_(0, 32)
                .m_171488_(-2.975F, -3.475F, -2.850F, 5.950F, 6.950F, 5.700F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(1.775F, 14.864F, -0.234F, -0.039F, 0.0F, 0.0F)); // Perna Direita da Calça
        rightArm.m_171599_("right_arm_0", CubeListBuilder.m_171558_().m_171514_(48, 48)
                .m_171488_(-2.850F, -1.600F, -2.850F, 4.450F, 13.200F, 5.700F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Manga Esquerda
        leftArm.m_171599_("left_arm_0", CubeListBuilder.m_171558_().m_171514_(41, 32)
                .m_171488_(-1.600F, -1.600F, -2.850F, 4.450F, 13.200F, 5.450F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Manga Direita

        return LayerDefinition.m_171565_(mesh, 128, 128);
    }
}

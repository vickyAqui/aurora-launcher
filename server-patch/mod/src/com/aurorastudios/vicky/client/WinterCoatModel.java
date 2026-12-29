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

/** Casaco de Inverno (bbmodel da Ivy) - 1 peça (peitoral): jaqueta + mangas. */
public class WinterCoatModel extends HumanoidModel<LivingEntity> {
    public WinterCoatModel(ModelPart root) { super(root); }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.m_171576_();

        root.m_171599_("head", CubeListBuilder.m_171558_(), PartPose.m_171419_(0.0F, 0.0F, 0.0F));
        root.m_171599_("hat", CubeListBuilder.m_171558_(), PartPose.m_171419_(0.0F, 0.0F, 0.0F));

        // Jaqueta (body)
        root.m_171599_("body",
                CubeListBuilder.m_171558_().m_171514_(16, 32)
                        .m_171488_(-4.85F, -0.6F, -2.85F, 9.7F, 13.2F, 5.7F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F));

        // Manga direita (right_arm)
        root.m_171599_("right_arm",
                CubeListBuilder.m_171558_().m_171514_(48, 48)
                        .m_171488_(-2.85F, -1.6F, -2.85F, 4.45F, 13.2F, 5.7F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(-5.0F, 2.0F, 0.0F));

        // Manga esquerda (left_arm)
        root.m_171599_("left_arm",
                CubeListBuilder.m_171558_().m_171514_(41, 32)
                        .m_171488_(-1.6F, -1.6F, -2.85F, 4.45F, 13.2F, 5.45F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(5.0F, 2.0F, 0.0F));

        root.m_171599_("right_leg", CubeListBuilder.m_171558_(), PartPose.m_171419_(-1.9F, 12.0F, 0.0F));
        root.m_171599_("left_leg", CubeListBuilder.m_171558_(), PartPose.m_171419_(1.9F, 12.0F, 0.0F));

        return LayerDefinition.m_171565_(mesh, 128, 128);
    }
}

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

/**
 * Modelo do Casaco de Inverno (bbmodel da Ivy, convertido p/ HumanoidModel).
 * Peitoral (CHESTPLATE): jaqueta + mangas. Coordenadas convertidas do Blockbench:
 *   MC x = bbOriginX - bbToX, MC y = bbOriginY - bbToY, MC z = bbFromZ - bbOriginZ
 *   PartPose = (-bbOriginX, 24-bbOriginY, bbOriginZ)
 */
public class WinterCoatModel extends HumanoidModel<LivingEntity> {
    public WinterCoatModel(ModelPart root) {
        super(root);
    }

    public static LayerDefinition createBodyLayer() {
        // Malha vazia (sem cubos base do humanoid) para n?o duplicar render.
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.m_171576_();

        root.m_171599_("head", CubeListBuilder.m_171558_(), PartPose.m_171419_(0.0F, 0.0F, 0.0F));
        root.m_171599_("hat", CubeListBuilder.m_171558_(), PartPose.m_171419_(0.0F, 0.0F, 0.0F));

        // Jaqueta (body): bb origin [0,24,0], from [-4,12,-2] to [4,24,2], uv 16,32, inflate 0.25
        root.m_171599_("body",
                CubeListBuilder.m_171558_().m_171514_(16, 32)
                        .m_171488_(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, new CubeDeformation(0.25F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F));

        // Manga direita (right_arm): bb origin [5,22,0], from [4,12,-2] to [7,24,2], uv 41,32, inflate 0.25
        // x = 5-7 = -2, y = 22-24 = -2, z = -2-0 = -2
        root.m_171599_("right_arm",
                CubeListBuilder.m_171558_().m_171514_(41, 32)
                        .m_171488_(-2.0F, -2.0F, -2.0F, 3.0F, 12.0F, 4.0F, new CubeDeformation(0.25F)),
                PartPose.m_171419_(-5.0F, 2.0F, 0.0F));

        // Manga esquerda (left_arm): bb origin [-5,22,0], from [-7,12,-2] to [-4,24,2], uv 48,48, inflate 0.25
        // x = -5 - (-4) = -1, y = 22-24 = -2, z = -2-0 = -2
        root.m_171599_("left_arm",
                CubeListBuilder.m_171558_().m_171514_(48, 48)
                        .m_171488_(-1.0F, -2.0F, -2.0F, 3.0F, 12.0F, 4.0F, new CubeDeformation(0.25F)),
                PartPose.m_171419_(5.0F, 2.0F, 0.0F));

        // Pernas vazias (peitoral n?o usa)
        root.m_171599_("right_leg", CubeListBuilder.m_171558_(), PartPose.m_171419_(-1.9F, 12.0F, 0.0F));
        root.m_171599_("left_leg", CubeListBuilder.m_171558_(), PartPose.m_171419_(1.9F, 12.0F, 0.0F));

        return LayerDefinition.m_171565_(mesh, 128, 128);
    }
}

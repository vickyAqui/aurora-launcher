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
 * Modelo do Casaco de Inverno (Blockbench da Ivy).
 * Peça de peito: jaqueta + mangas + aquecedores de perna (no corpo).
 * Geometria convertida do .bbmodel; inflate extra para encaixar melhor.
 */
public class WinterCoatModel extends HumanoidModel<LivingEntity> {
    public WinterCoatModel(ModelPart root) {
        super(root);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.m_171576_();

        // Humanoid base (vazio)
        PartDefinition head = root.m_171599_("head", CubeListBuilder.m_171558_(), PartPose.m_171419_(0.0F, 0.0F, 0.0F));
        root.m_171599_("hat", CubeListBuilder.m_171558_(), PartPose.m_171419_(0.0F, 0.0F, 0.0F));
        PartDefinition body = root.m_171599_("body", CubeListBuilder.m_171558_(), PartPose.m_171419_(0.0F, 0.0F, 0.0F));
        PartDefinition rightArm = root.m_171599_("right_arm", CubeListBuilder.m_171558_(), PartPose.m_171419_(-5.0F, 2.0F, 0.0F));
        PartDefinition leftArm = root.m_171599_("left_arm", CubeListBuilder.m_171558_(), PartPose.m_171419_(5.0F, 2.0F, 0.0F));
        root.m_171599_("right_leg", CubeListBuilder.m_171558_(), PartPose.m_171419_(-1.9F, 12.0F, 0.0F));
        root.m_171599_("left_leg", CubeListBuilder.m_171558_(), PartPose.m_171419_(1.9F, 12.0F, 0.0F));

        // ---- head ----
        head.m_171599_("head_c0", CubeListBuilder.m_171558_().m_171514_(32, 0)
                .m_171488_(-4.250F, -8.250F, -4.250F, 8.500F, 8.500F, 8.500F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Chap├®u
        head.m_171599_("head_c1", CubeListBuilder.m_171558_().m_171514_(54, 20)
                .m_171488_(-0.750F, -2.375F, -3.250F, 1.500F, 4.750F, 6.500F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-4.0F, -3.375F, -0.250F, 0.0F, 0.0F, 0.393F)); // cube
        head.m_171599_("head_c2", CubeListBuilder.m_171558_().m_171514_(55, 33)
                .m_171488_(-1.0F, -2.500F, -3.500F, 2.0F, 5.0F, 7.0F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-3.950F, -3.0F, -0.250F, 0.0F, 0.0F, 0.393F)); // cube
        head.m_171599_("head_c3", CubeListBuilder.m_171558_().m_171514_(54, 20)
                .m_171488_(-0.750F, -2.125F, -3.250F, 1.500F, 4.250F, 6.500F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-0.832F, -6.376F, -0.137F, 0.0F, -0.262F, 1.571F)); // cube
        head.m_171599_("head_c4", CubeListBuilder.m_171558_().m_171514_(55, 33)
                .m_171488_(-1.0F, -2.250F, -3.500F, 2.0F, 4.500F, 7.0F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-1.148F, -6.186F, -0.221F, 0.0F, -0.262F, 1.571F)); // cube
        head.m_171599_("head_c5", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-0.750F, -2.375F, -4.0F, 1.500F, 4.750F, 8.0F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(0.004F, -2.875F, -3.829F, -0.393F, -1.571F, 0.0F)); // cube
        head.m_171599_("head_c6", CubeListBuilder.m_171558_().m_171514_(55, 32)
                .m_171488_(-1.0F, -2.500F, -4.250F, 2.0F, 5.0F, 8.500F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(0.004F, -2.500F, -3.779F, -0.393F, -1.571F, 0.0F)); // cube
        head.m_171599_("head_c7", CubeListBuilder.m_171558_().m_171514_(54, 18)
                .m_171488_(-0.750F, -1.375F, -4.0F, 1.500F, 2.750F, 8.0F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-0.755F, -4.325F, 3.521F, 1.571F, -0.995F, 1.963F)); // cube
        head.m_171599_("head_c8", CubeListBuilder.m_171558_().m_171514_(55, 32)
                .m_171488_(-0.785F, -1.500F, -4.250F, 1.570F, 3.0F, 8.500F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-0.823F, -4.220F, 3.358F, 1.571F, -0.995F, 1.963F)); // cube
        head.m_171599_("head_c9", CubeListBuilder.m_171558_().m_171514_(73, 33)
                .m_171488_(-1.0F, -2.500F, -3.500F, 2.0F, 5.0F, 7.0F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(3.950F, -3.0F, -0.250F, 0.0F, 0.0F, -0.393F)); // cube
        head.m_171599_("head_c10", CubeListBuilder.m_171558_().m_171514_(72, 20)
                .m_171488_(-0.750F, -2.375F, -3.250F, 1.500F, 4.750F, 6.500F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(4.0F, -3.375F, -0.250F, 0.0F, 0.0F, -0.393F)); // cube
        head.m_171599_("head_c11", CubeListBuilder.m_171558_().m_171514_(72, 20)
                .m_171488_(-0.750F, -2.375F, -3.250F, 1.500F, 4.750F, 6.500F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(4.0F, -3.375F, -0.250F, 0.0F, 0.0F, -0.393F)); // cube
        head.m_171599_("head_c12", CubeListBuilder.m_171558_().m_171514_(73, 33)
                .m_171488_(-1.0F, -2.500F, -3.500F, 2.0F, 5.0F, 7.0F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(3.950F, -3.0F, -0.250F, 0.0F, 0.0F, -0.393F)); // cube
        head.m_171599_("head_c13", CubeListBuilder.m_171558_().m_171514_(72, 20)
                .m_171488_(-0.750F, -2.125F, -3.250F, 1.500F, 4.250F, 6.500F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(0.832F, -6.376F, -0.137F, 0.0F, 0.262F, -1.571F)); // cube
        head.m_171599_("head_c14", CubeListBuilder.m_171558_().m_171514_(73, 33)
                .m_171488_(-1.0F, -2.250F, -3.500F, 2.0F, 4.500F, 7.0F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(1.148F, -6.186F, -0.221F, 0.0F, 0.262F, -1.571F)); // cube
        head.m_171599_("head_c15", CubeListBuilder.m_171558_().m_171514_(73, 32)
                .m_171488_(-1.0F, -2.500F, -4.250F, 2.0F, 5.0F, 8.500F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-0.004F, -2.500F, -3.779F, -0.393F, 1.571F, 0.0F)); // cube
        head.m_171599_("head_c16", CubeListBuilder.m_171558_().m_171514_(72, 18)
                .m_171488_(-0.750F, -2.375F, -4.0F, 1.500F, 4.750F, 8.0F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-0.004F, -2.875F, -3.829F, -0.393F, 1.571F, 0.0F)); // cube
        // ---- body ----
        body.m_171599_("body_c0", CubeListBuilder.m_171558_().m_171514_(16, 32)
                .m_171488_(-4.800F, -0.550F, -2.800F, 9.600F, 13.100F, 5.600F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Jaqueta
        body.m_171599_("body_c1", CubeListBuilder.m_171558_().m_171514_(0, 48)
                .m_171488_(-2.750F, -3.125F, -2.500F, 5.500F, 6.250F, 5.0F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(-2.060F, 14.869F, -0.234F, -0.040F, 0.0F, 0.131F)); // Perna Esquerda da Cal├ºa
        body.m_171599_("body_c2", CubeListBuilder.m_171558_().m_171514_(0, 32)
                .m_171488_(-2.625F, -3.125F, -2.500F, 5.250F, 6.250F, 5.0F, new CubeDeformation(0.0F)),
                PartPose.m_171423_(2.176F, 14.853F, -0.234F, -0.040F, 0.0F, -0.140F)); // Perna Direita da Cal├ºa
        // ---- right_arm ----
        rightArm.m_171599_("right_arm_c0", CubeListBuilder.m_171558_().m_171514_(48, 48)
                .m_171488_(-2.800F, -1.550F, -2.800F, 4.350F, 13.100F, 5.600F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Manga Esquerda
        // ---- left_arm ----
        leftArm.m_171599_("left_arm_c0", CubeListBuilder.m_171558_().m_171514_(41, 32)
                .m_171488_(-1.550F, -1.550F, -2.800F, 4.350F, 13.100F, 5.350F, new CubeDeformation(0.0F)),
                PartPose.m_171419_(0.0F, 0.0F, 0.0F)); // Manga Direita

        return LayerDefinition.m_171565_(mesh, 128, 128);
    }
}

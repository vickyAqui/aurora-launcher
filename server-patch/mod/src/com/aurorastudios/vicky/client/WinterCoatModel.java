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

/** Casaco de Inverno - conversao fiel do Winter coat.bbmodel (codec Modded Entity, flip_y). */
public class WinterCoatModel extends HumanoidModel<LivingEntity> {
    public WinterCoatModel(ModelPart root) { super(root); }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.m_171576_();

        PartDefinition head = root.m_171599_("head", CubeListBuilder.m_171558_()
                .m_171514_(0, 0).m_171488_(-5.0F, -9.0F, -4.0F, 10.0F, 9.0F, 9.0F, new CubeDeformation(0.0F))
                .m_171514_(32, 0).m_171488_(-5.0F, -9.0F, -4.0F, 10.0F, 9.0F, 9.0F, new CubeDeformation(0.25F))
                , PartPose.m_171419_(0.0F, 0.0F, 0.0F));
        PartDefinition hat = root.m_171599_("hat", CubeListBuilder.m_171558_(), PartPose.m_171419_(0.0F, 0.0F, 0.0F));
        PartDefinition ear = head.m_171599_("ear", CubeListBuilder.m_171558_(), PartPose.m_171419_(4.09567F, -3.76903F, 0.25F));
        PartDefinition cube_r1 = ear.m_171599_("cube_r1", CubeListBuilder.m_171558_()
                .m_171514_(54, 18).m_171488_(-2.0F, -3.0F, -3.25F, 4.0F, 6.0F, 8.0F, new CubeDeformation(0.0F))
                , PartPose.m_171423_(-0.14567F, 0.26903F, -0.25F, 0.0F, 0.0F, -0.392699F));
        PartDefinition cube_r1_1 = ear.m_171599_("cube_r1_1", CubeListBuilder.m_171558_()
                .m_171514_(54, 18).m_171488_(-1.75F, -2.75F, -3.0F, 3.5F, 5.75F, 7.5F, new CubeDeformation(0.0F))
                , PartPose.m_171423_(-0.09567F, -0.23097F, -0.25F, 0.0F, 0.0F, -0.392699F));
        PartDefinition ear4 = head.m_171599_("ear4", CubeListBuilder.m_171558_(), PartPose.m_171423_(1.25457F, -6.40026F, 0.25F, 0.0F, -0.261799F, -1.178097F));
        PartDefinition cube_r1_2 = ear4.m_171599_("cube_r1_2", CubeListBuilder.m_171558_()
                .m_171514_(54, 18).m_171488_(-2.0F, -3.0F, -3.25F, 4.0F, 5.5F, 8.0F, new CubeDeformation(0.0F))
                , PartPose.m_171423_(-0.24026F, -0.26968F, -0.25F, 0.0F, 0.0F, -0.392699F));
        PartDefinition cube_r1_3 = ear4.m_171599_("cube_r1_3", CubeListBuilder.m_171558_()
                .m_171514_(54, 18).m_171488_(-1.75F, -2.75F, -3.0F, 3.5F, 5.25F, 7.5F, new CubeDeformation(0.0F))
                , PartPose.m_171423_(-0.19026F, -0.76968F, -0.25F, 0.0F, 0.0F, -0.392699F));
        PartDefinition ear3 = head.m_171599_("ear3", CubeListBuilder.m_171558_(), PartPose.m_171423_(-0.00433F, -3.26903F, 3.925F, 0.0F, -1.570796F, 0.0F));
        PartDefinition cube_r1_4 = ear3.m_171599_("cube_r1_4", CubeListBuilder.m_171558_()
                .m_171514_(54, 18).m_171488_(-2.0F, -3.0F, -4.0F, 4.0F, 6.0F, 9.5F, new CubeDeformation(0.0F))
                , PartPose.m_171423_(-0.14567F, 0.26903F, -0.25F, 0.0F, 0.0F, -0.392699F));
        PartDefinition cube_r1_5 = ear3.m_171599_("cube_r1_5", CubeListBuilder.m_171558_()
                .m_171514_(54, 18).m_171488_(-1.75F, -2.75F, -3.75F, 3.5F, 5.75F, 9.0F, new CubeDeformation(0.0F))
                , PartPose.m_171423_(-0.09567F, -0.23097F, -0.25F, 0.0F, 0.0F, -0.392699F));
        PartDefinition ear6 = head.m_171599_("ear6", CubeListBuilder.m_171558_(), PartPose.m_171423_(-0.00433F, -5.49403F, -3.425F, -1.570796F, -0.994838F, -1.570796F));
        PartDefinition cube_r1_6 = ear6.m_171599_("cube_r1_6", CubeListBuilder.m_171558_()
                .m_171514_(54, 18).m_171488_(-1.575F, -1.25F, -4.75F, 3.575F, 4.0F, 10.0F, new CubeDeformation(0.0F))
                , PartPose.m_171423_(-0.14567F, 0.26903F, -0.25F, 0.0F, 0.0F, -0.392699F));
        PartDefinition cube_r1_7 = ear6.m_171599_("cube_r1_7", CubeListBuilder.m_171558_()
                .m_171514_(54, 18).m_171488_(-1.75F, -0.75F, -4.5F, 3.5F, 3.75F, 9.5F, new CubeDeformation(0.0F))
                , PartPose.m_171423_(-0.09567F, -0.23097F, -0.25F, 0.0F, 0.0F, -0.392699F));
        PartDefinition ear2 = head.m_171599_("ear2", CubeListBuilder.m_171558_(), PartPose.m_171419_(-4.09567F, -3.76903F, 0.25F));
        PartDefinition cube_r1_8 = ear2.m_171599_("cube_r1_8", CubeListBuilder.m_171558_()
                .m_171514_(54, 18).m_171488_(-2.0F, -3.0F, -3.25F, 4.0F, 6.0F, 8.0F, new CubeDeformation(0.0F))
                .m_171514_(54, 18).m_171488_(-2.0F, -3.0F, -3.25F, 4.0F, 6.0F, 8.0F, new CubeDeformation(0.0F))
                , PartPose.m_171423_(0.14567F, 0.26903F, -0.25F, 0.0F, 0.0F, 0.392699F));
        PartDefinition cube_r1_9 = ear2.m_171599_("cube_r1_9", CubeListBuilder.m_171558_()
                .m_171514_(54, 18).m_171488_(-1.75F, -2.75F, -3.0F, 3.5F, 5.75F, 7.5F, new CubeDeformation(0.0F))
                .m_171514_(54, 18).m_171488_(-1.75F, -2.75F, -3.0F, 3.5F, 5.75F, 7.5F, new CubeDeformation(0.0F))
                , PartPose.m_171423_(0.09567F, -0.23097F, -0.25F, 0.0F, 0.0F, 0.392699F));
        PartDefinition ear5 = head.m_171599_("ear5", CubeListBuilder.m_171558_(), PartPose.m_171423_(-1.25457F, -6.40026F, 0.25F, 0.0F, 0.261799F, 1.178097F));
        PartDefinition cube_r1_10 = ear5.m_171599_("cube_r1_10", CubeListBuilder.m_171558_()
                .m_171514_(54, 18).m_171488_(-2.0F, -3.0F, -3.25F, 4.0F, 5.5F, 8.0F, new CubeDeformation(0.0F))
                , PartPose.m_171423_(0.24026F, -0.26968F, -0.25F, 0.0F, 0.0F, 0.392699F));
        PartDefinition cube_r1_11 = ear5.m_171599_("cube_r1_11", CubeListBuilder.m_171558_()
                .m_171514_(54, 18).m_171488_(-1.75F, -2.75F, -3.0F, 3.5F, 5.25F, 7.5F, new CubeDeformation(0.0F))
                , PartPose.m_171423_(0.19026F, -0.76968F, -0.25F, 0.0F, 0.0F, 0.392699F));
        PartDefinition ear7 = head.m_171599_("ear7", CubeListBuilder.m_171558_(), PartPose.m_171423_(0.00433F, -3.26903F, 3.925F, 0.0F, 1.570796F, 0.0F));
        PartDefinition cube_r1_12 = ear7.m_171599_("cube_r1_12", CubeListBuilder.m_171558_()
                .m_171514_(54, 18).m_171488_(-1.75F, -2.75F, -3.75F, 3.5F, 5.75F, 9.0F, new CubeDeformation(0.0F))
                , PartPose.m_171423_(0.09567F, -0.23097F, -0.25F, 0.0F, 0.0F, 0.392699F));
        PartDefinition cube_r1_13 = ear7.m_171599_("cube_r1_13", CubeListBuilder.m_171558_()
                .m_171514_(54, 18).m_171488_(-2.0F, -3.0F, -4.0F, 4.0F, 6.0F, 9.5F, new CubeDeformation(0.0F))
                , PartPose.m_171423_(0.14567F, 0.26903F, -0.25F, 0.0F, 0.0F, 0.392699F));
        PartDefinition body = root.m_171599_("body", CubeListBuilder.m_171558_()
                .m_171514_(16, 16).m_171488_(-4.75F, 0.0F, -3.0F, 9.5F, 12.0F, 6.0F, new CubeDeformation(0.0F))
                .m_171514_(16, 32).m_171488_(-4.75F, 0.0F, -3.0F, 9.5F, 12.0F, 6.0F, new CubeDeformation(0.25F))
                , PartPose.m_171419_(0.0F, 0.0F, 0.0F));
        PartDefinition left_leg = root.m_171599_("left_leg", CubeListBuilder.m_171558_()
                .m_171514_(16, 48).m_171488_(-3.25F, 0.25F, -3.0F, 6.0F, 6.0F, 6.0F, new CubeDeformation(0.0F))
                .m_171514_(0, 48).m_171488_(-3.25F, 0.25F, -3.0F, 6.0F, 5.75F, 6.0F, new CubeDeformation(0.25F))
                , PartPose.m_171423_(1.9F, 11.740941F, 0.111303F, 0.03927F, 0.0F, -0.1309F));
        PartDefinition right_leg = root.m_171599_("right_leg", CubeListBuilder.m_171558_()
                .m_171514_(0, 16).m_171488_(-2.75F, 0.0F, -3.0F, 5.75F, 6.0F, 6.0F, new CubeDeformation(0.0F))
                .m_171514_(0, 32).m_171488_(-2.75F, 0.0F, -3.0F, 5.75F, 5.75F, 6.0F, new CubeDeformation(0.25F))
                , PartPose.m_171423_(-1.9F, 11.990748F, 0.121118F, 0.03927F, 0.0F, 0.139626F));
        PartDefinition left_arm = root.m_171599_("left_arm", CubeListBuilder.m_171558_()
                .m_171514_(32, 48).m_171488_(-1.0F, -1.0F, -3.0F, 3.75F, 12.0F, 6.0F, new CubeDeformation(0.0F))
                .m_171514_(48, 48).m_171488_(-1.0F, -1.0F, -3.0F, 3.75F, 12.0F, 6.0F, new CubeDeformation(0.25F))
                , PartPose.m_171423_(5.0F, 1.0F, 0.0F, 0.0F, 0.0F, -0.1309F));
        PartDefinition right_arm = root.m_171599_("right_arm", CubeListBuilder.m_171558_()
                .m_171514_(40, 16).m_171488_(-2.75F, -1.0F, -3.0F, 3.75F, 12.0F, 6.0F, new CubeDeformation(0.0F))
                .m_171514_(41, 32).m_171488_(-2.75F, -1.0F, -3.0F, 3.75F, 12.0F, 6.0F, new CubeDeformation(0.25F))
                , PartPose.m_171423_(-5.0F, 1.0F, 0.0F, 0.0F, 0.0F, 0.1309F));

        return LayerDefinition.m_171565_(mesh, 129, 129);
    }
}

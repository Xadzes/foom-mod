package com.foom.client;

import com.foom.entity.FoomMerchant;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

final class FoomMerchantRenderer extends EntityRenderer<FoomMerchant> {
    private static final ResourceLocation SKIN = ResourceLocation.withDefaultNamespace("textures/block/white_wool.png");
    private static final int BLUE=0xff649bbd, LIGHT=0xff92ccdb, SHADE=0xff365977, INK=0xff20223c,
            GOLD=0xffffc15a, BRASS=0xffb06a35, SILK=0xff64368c, RUBY=0xffac2042;
    private final ModelPart cube;

    FoomMerchantRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=.85F;
        var mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("box", CubeListBuilder.create().texOffs(0,0)
                .addBox(-4,-4,-4,8,8,8), PartPose.ZERO);
        cube=LayerDefinition.create(mesh,32,16).bakeRoot().getChild("box");
    }

    private record Draw(ModelPart cube, PoseStack stack, VertexConsumer buffer, int light) {
        void box(int color,double x,double y,double z,double w,double h,double d) {
            stack.pushPose();
            stack.translate(x,y,z);
            stack.scale((float)w*2,(float)h*2,(float)d*2);
            cube.render(stack,buffer,light,OverlayTexture.NO_OVERLAY,color);
            stack.popPose();
        }
    }

    @Override public ResourceLocation getTextureLocation(FoomMerchant entity) { return SKIN; }

    @Override public void render(FoomMerchant seller,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        var m=new Draw(cube,pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light);
        float time=seller.tickCount+partial;
        pose.pushPose();
        pose.scale(1/16F,1/16F,1/16F);
        m.box(SILK,0,2,1,25,4,20);
        m.box(GOLD,0,2,1,25.4,1,20.4);
        for(int i=0;i<4;i++){
            int y=6+i*6,w=23-i*2;
            m.box(SHADE,0,y-1,2,w,6,16);
            m.box(i==1?SILK:BLUE,0,y,1,w-1,6,16);
            for(int s:new int[]{-1,1}){
                m.box(LIGHT,s*(w/2.-3),y+1,-7.2,2,2,1);
                m.box(SHADE,s*w/2.,y,0,4,4,6);
                m.box(BLUE,s*(w/2.+1),y-1,-3,4,4,5);
                m.box(i==1?GOLD:LIGHT,s*(w/2.+1),y-2,-6,3,2,2);
            }
        }
        m.box(GOLD,0,11,-7.5,19,1,1);
        m.box(BRASS,0,12,-8,5,5,2);
        m.box(0xffcc79ff,0,12,-9,3,3,1);
        m.box(SILK,0,26,0,20,4,17);
        m.box(GOLD,0,25,0,20.5,1,17.5);
        pose.pushPose();
        double breath=Math.sin(time*.084)*.42;
        pose.translate(0,breath,0);
        m.box(BLUE,0,32,-1,18,11,15);
        m.box(LIGHT,0,37,-1,14,3,12);
        m.box(SHADE,0,29,-8,14,5,4);
        m.box(LIGHT,0,30,-9,12,3,3);
        m.box(INK,0,29,-11,7,1,1);
        m.box(GOLD,0,33,-10,5,1,1);
        m.box(BLUE,0,31.5,-11,3,3,3);
        for(int s:new int[]{-1,1}){
            m.box(BLUE,s*6,39,0,1.5,5,1.5);
            m.box(GOLD,s*6,42,0,2,2,2);
            m.box(BRASS,s*4.5,33,-9.5,7,6,2);
            m.box(RUBY,s*4.5,33,-10.7,5,4,1);
            m.box(0xffffa88b,s*4.5-1,34,-11.3,1.5,1,1);
            m.box(SHADE,s*5,36,-9,7,1.5,2);
            m.box(GOLD,s*9,31,0,2,3,2);
        }
        pose.popPose();
        // Brass incense vessel and flexible hose.
        m.box(BRASS,-15,2,-6,7,3,7);
        m.box(SILK,-15,5,-6,6,4,6);
        m.box(GOLD,-15,10,-6,2,7,2);
        m.box(BRASS,-15,14,-6,7,1,7);
        m.box(0xffae5bff,-15,15,-6,3,2,3);
        for(int i=0;i<=15;i++){
            double t=i/15.;
            m.box(i==15||i==0?GOLD:INK,-15+15*t,9+(20+breath)*t-7*Math.sin(t*Math.PI),-7-5*t,1.4,2.8,1.4);
        }
        pose.popPose();
        super.render(seller,yaw,partial,pose,buffers,light);
    }
}

package com.mint.goetyoutlands.client.renderer;

import com.mint.goetyoutlands.client.model.OutlandsChimeraModel;
import com.mint.goetyoutlands.common.entity.OutlandsChimera;
import com.mint.goetyoutlands.common.entity.OutlandsChimeraRig;
import com.mint.goetyoutlands.common.entity.projectile.OutlandsChimeraEnergyBolt;
import com.mint.goetyoutlands.common.entity.projectile.OutlandsChimeraMissile;
import org.joml.Quaternionf;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class OutlandsChimeraRenderer extends EntityRenderer<OutlandsChimera> {
    private static ResourceLocation texture(String s){return ResourceLocation.fromNamespaceAndPath("goety_outlands","textures/entity/outlands_chimera/"+s+".png");}
    private static final ResourceLocation BASE=texture("outlands_chimera");
    private static final RenderType BODY=RenderType.entityCutoutNoCull(BASE),GLOW=RenderType.entityTranslucentEmissive(texture("outlands_chimera_glow"),false);
    private final OutlandsChimeraModel model;
    private final OutlandsChimeraRig.Pose rig=OutlandsChimeraRig.INSTANCE.new Pose();
    private static final class Sheet {
        final RenderType[] pages;final int cols,rows,count;
        Sheet(String name,int cols,int rows,int count){this.cols=cols;this.rows=rows;this.count=count;pages=new RenderType[(count+cols*rows-1)/(cols*rows)];
            for(int i=0;i<pages.length;i++)pages[i]=RenderType.entityTranslucentEmissive(texture("fx/"+name+"_"+i),false);}
        void quad(PoseStack poses,MultiBufferSource buffers,int frame,Vec3 a,Vec3 b,Vec3 h,float left,float right){
            if(frame<0 || frame>=count)return;int col=frame%cols,row=(frame/cols)%rows;VertexConsumer out=buffers.getBuffer(pages[frame/(cols*rows)]);
            float u0=(col+left)/cols,u1=(col+right)/cols,v0=(float)row/rows,v1=(row+1f)/rows;
            vertices(poses.last(),out,a,b,h,u0,u1,v0,v1);}
    }
    private static final Sheet BEAM=new Sheet("laser_cycle",4,8,32);
    private static final Sheet FLASH=new Sheet("gun_flash_cycle",4,2,8);
    private static final Sheet TRACER=new Sheet("gun_trace",1,1,1);
    private static final int[] BEAM_FRAMES={0,8,16,24,32,39,44,48,50,52,54,56,58,60,62,64,66,69,72,75,78,81,84,87,119,122,125,128,132,137,143,152};
    private static final Sheet CHARGE=new Sheet("charge",8,5,36), IGNITION=new Sheet("missile_ignition",7,4,28);
    private static final String[] NOZZLES={"quad_nozzle_fl","quad_nozzle_fr","quad_nozzle_ml","quad_nozzle_mr"};
    private static final Sheet[] JETS={new Sheet("quad_jet_fl",16,8,114),new Sheet("quad_jet_fr",16,8,114),new Sheet("quad_jet_ml",16,8,114),new Sheet("quad_jet_mr",16,8,114)};
    public OutlandsChimeraRenderer(EntityRendererProvider.Context ctx){super(ctx);model=new OutlandsChimeraModel(ctx.getResourceManager());shadowRadius=4.8f;}
    @Override public ResourceLocation getTextureLocation(OutlandsChimera mob){return BASE;}
    @Override public boolean shouldRender(OutlandsChimera mob, Frustum frustum,double x,double y,double z){
        if(super.shouldRender(mob,frustum,x,y,z))return true;
        boolean laser=mob.action()==OutlandsChimera.Action.LASER;
        if(!laser && mob.action()!=OutlandsChimera.Action.GUN || mob.shotReach()<=0)return false;
        mob.pose(rig,1);String socket=laser?"muzzle":"gun";Vec3 start=mob.position().add(rig.socket(socket));
        Vec3 axis=laser && mob.age(0)>=20?mob.beamDirection():rig.forward(socket);
        return frustum.isVisible(new AABB(start,start.add(axis.scale(mob.shotReach()))).inflate(3));}
    @Override public void render(OutlandsChimera mob,float yaw,float partial,PoseStack poses,MultiBufferSource buffers,int light){
        if(!mob.isInvisible()){mob.pose(rig,partial);int overlay=OverlayTexture.pack(0,OverlayTexture.v(mob.hurtTime>0 || mob.deathTime>0));
            model.draw(rig,poses.last(),buffers.getBuffer(BODY),light,overlay);
            model.draw(rig,poses.last(),buffers.getBuffer(GLOW),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
            if(mob.isAlive())effects(mob,partial,poses,buffers);}
        super.render(mob,yaw,partial,poses,buffers,light);}
    private Vec3 right(){Vector3f v=entityRenderDispatcher.cameraOrientation().transform(new Vector3f(1,0,0));return new Vec3(v.x,v.y,v.z);}
    private Vec3 up(){Vector3f v=entityRenderDispatcher.cameraOrientation().transform(new Vector3f(0,1,0));return new Vec3(v.x,v.y,v.z);}
    private void effects(OutlandsChimera mob,float partial,PoseStack pose,MultiBufferSource buf){
        float age=mob.age(partial);int f=(int)(age*2.5f);var a=mob.action();
        if(a==OutlandsChimera.Action.MISSILE){
            Vec3 side=right().scale(45.22968/32),h=up().scale(45.22968/32);
            for(int i=0;i<OutlandsChimeraRig.TUBES;i++){
                int frame=(int)Math.floor((age*.05-OutlandsChimeraRig.INSTANCE.releaseSeconds(i)+.18)*50);
                if(frame<0 || frame>=28)continue;Vec3 lip=rig.tubeLip(i);IGNITION.quad(pose,buf,frame,lip.subtract(side),lip.add(side),h,0,1);
            }return;
        }
        if(a==OutlandsChimera.Action.QUAD){int frame=(int)Math.floor((age*.05-.54)*50);if(frame<0||frame>=114||age>=56)return;
            Vec3 side=right().multiply(1,0,1).normalize().scale(2.0934375),h=new Vec3(0,9.75,0);
            for(int i=0;i<4;i++){Vec3 p=rig.socket(NOZZLES[i]);JETS[i].quad(pose,buf,frame,p.subtract(side),p.add(side),h,0,1);}return;}
        if(a==OutlandsChimera.Action.ENERGY){int frame=(int)(age*5.3f);if(frame<36){Vec3 p=rig.socket("muzzle"),side=right().scale(1.92);CHARGE.quad(pose,buf,frame,p.subtract(side),p.add(side),up().scale(1.92),0,1);}return;}
        boolean laser=a==OutlandsChimera.Action.LASER;if(!laser && a!=OutlandsChimera.Action.GUN)return;
        Vec3 p=rig.socket(laser?"muzzle":"gun"),world=mob.getPosition(partial).add(p);
        Vec3 axis=laser && age>=20?mob.beamDirection():rig.forward(laser?"muzzle":"gun");
        Vec3 toCamera=entityRenderDispatcher.camera.getPosition().subtract(world);
        Vec3 vertical=axis.cross(toCamera).normalize();
        if(vertical.lengthSqr()<.01)vertical=up();
        if(vertical.dot(up())<0)vertical=vertical.reverse();
        if(!laser){renderGun(mob,age*.05f,partial,buf,pose,p,axis,vertical);return;}
        if(f<0 || f>=162)return;
        int tile=beamTile(f);double length=clearLength(mob,world,axis);
        double near=Math.min(2.56,length*.30),far=Math.max(near,length-1.52);
        Vec3 h=vertical.scale(2.88);
        beamPart(pose,buf,tile,p,axis,h,-1.92,0,0,96);
        beamPart(pose,buf,tile,p,axis,h,0,near,96,224);
        beamPart(pose,buf,tile,p,axis,h,near,far,224,480);
        beamPart(pose,buf,tile,p,axis,h,far,length,480,704);
    }
    private static int beamTile(int f){
        if(f>=66 && f<119)return 16+(f-66)/3%8;
        int best=0;
        while(best+1<BEAM_FRAMES.length && 2*f>=BEAM_FRAMES[best]+BEAM_FRAMES[best+1])best++;
        return best;
    }
    private static double clearLength(OutlandsChimera mob,Vec3 start,Vec3 axis){
        Vec3 end=mob.weaponSight().trace(mob,start,start.add(axis.scale(mob.shotReach()))).getLocation();
        return start.distanceTo(end);
    }
    private static void beamPart(PoseStack pose,MultiBufferSource buf,int tile,Vec3 p,Vec3 axis,Vec3 h,double a,double b,int u,int v){
        if(b>a)BEAM.quad(pose,buf,tile,p.add(axis.scale(a)),p.add(axis.scale(b)),h,u/704f,v/704f);
    }
    private static double sweep(double age){return 1.03*Math.cos(Math.PI*age/.48);}
    private void renderGun(OutlandsChimera mob,float time,float partial,MultiBufferSource buf,PoseStack pose,Vec3 p,Vec3 axis,Vec3 up){
        double start=time>=2.12?2.12:.64,end=start<1?1.88:3.36,age=time-start;
        if(age<0 || time>end+.24)return;
        Vec3 side=rig.right("gun"),world=mob.getPosition(partial);
        int shot=(int)Math.floor(age*32);
        double clear=clearLength(mob,world.add(p.add(side.scale(sweep(age)))),axis);
        if(time<end){
            Vec3 mouth=p.add(side.scale(sweep(age)));
            double free=clear;
            double extent=Math.min(13.8,9+.12*free),visible=Math.min(extent,free);
            double power=Math.min(1,Math.min(age/.06,(end-time)/.08));
            int tile=(int)(age*50)%8;
            if(visible>.01 && power>0)FLASH.quad(pose,buf,tile,mouth.add(axis.scale(-extent*12/436)),mouth.add(axis.scale(visible)),
                    up.scale(1.44*power),0,(float)((12+436*visible/extent)/448));
        }
        int finalShot=Math.min(shot,(int)Math.ceil((end-start)*32)-1);
        // Each streak keeps the lateral outlet at its own emission time.
        for(int i=Math.max(0,shot-6);i<=finalShot;i++){
            double since=age-i/32.0,head=since*Math.max(205,5*mob.shotReach()),tail=Math.max(0,head-2.8);
            if(since<0 || tail>=mob.shotReach())continue;
            Vec3 origin=p.add(side.scale(sweep(i/32.0)));double stop=clearLength(mob,world.add(origin),axis);
            if(tail<stop && head>0)TRACER.quad(pose,buf,0,origin.add(axis.scale(tail)),origin.add(axis.scale(Math.min(head,stop))),up.scale(.075),0,1);
        }
    }
    private static void vertices(PoseStack.Pose pose,VertexConsumer out,Vec3 a,Vec3 b,Vec3 up,float u0,float u1,float v0,float v1){
        vertex(pose,out,a.add(up),u0,v0);vertex(pose,out,a.subtract(up),u0,v1);vertex(pose,out,b.subtract(up),u1,v1);vertex(pose,out,b.add(up),u1,v0);}
    private static void vertex(PoseStack.Pose p,VertexConsumer out,Vec3 v,float u,float t){out.vertex(p.pose(),(float)v.x,(float)v.y,(float)v.z).color(255,255,255,255)
            .uv(u,t).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(p.normal(),0,1,0).endVertex();}

    public static final class Missile extends EntityRenderer<OutlandsChimeraMissile> {
        private static final Sheet EXHAUST=new Sheet("missile_exhaust",1,1,1);
        private static final Sheet[] WAKE={new Sheet("missile_trail_1",1,1,1),new Sheet("missile_trail_2",1,1,1),new Sheet("missile_trail_3",1,1,1)};
        private static final double[] HISTORY={.022*20,.099*20,.213*20,.345*20};
        private final OutlandsChimeraModel model;
        private final Quaternionf rotation=new Quaternionf();
        public Missile(EntityRendererProvider.Context ctx){super(ctx);model=new OutlandsChimeraModel(ctx.getResourceManager());}
        @Override public ResourceLocation getTextureLocation(OutlandsChimeraMissile m){return BASE;}
        private Vec3 history(OutlandsChimeraMissile m,double t,Vec3 origin){
            t=Math.max(0,t);return m.point(t).subtract(origin).subtract(m.direction(t).scale(5.5/16));
        }
        @Override public void render(OutlandsChimeraMissile m,float yaw,float partial,PoseStack pose,MultiBufferSource buf,int light){
            if(!m.hasPath() || m.isInvisible())return;
            float t=m.renderAge(partial);int i=m.tube();Vec3 origin=m.getPosition(partial),world=m.point(t),tip=world.subtract(origin),dir=m.direction(t);
            Vec3 rest=OutlandsChimeraRig.INSTANCE.tipAxis(i),eye=entityRenderDispatcher.camera.getPosition().subtract(world).normalize();
            pose.pushPose();pose.translate(tip.x,tip.y,tip.z);
            pose.mulPose(rotation.rotationTo((float)rest.x,(float)rest.y,(float)rest.z,(float)dir.x,(float)dir.y,(float)dir.z));
            model.drawTip(i,pose.last(),buf.getBuffer(BODY),light);model.drawTip(i,pose.last(),buf.getBuffer(GLOW),LightTexture.FULL_BRIGHT);pose.popPose();
            Vec3 newer=history(m,t-HISTORY[0],origin);
            for(int j=0;j<WAKE.length;j++){
                Vec3 older=history(m,t-HISTORY[j+1],origin),along=newer.subtract(older);Vec3 normal=eye.cross(along).normalize();
                if(along.lengthSqr()>1.e-8 && normal.lengthSqr()>.01)WAKE[j].quad(pose,buf,0,older,newer,normal.scale(7.75/32),0,1);
                newer=older;
            }
            Vec3 flat=dir.subtract(eye.scale(dir.dot(eye))).normalize();
            if(flat.lengthSqr()<.01){Vector3f r=entityRenderDispatcher.camera.getLeftVector();flat=new Vec3(r.x,r.y,r.z);}
            float pulse=OutlandsChimeraRig.INSTANCE.exhaust(i,t*.05f);Vec3 tail=tip.subtract(dir.scale(5.0/16)),w=flat.scale(26.412698/16*pulse);
            EXHAUST.quad(pose,buf,0,tail.subtract(w.scale(52.0/64)),tail.add(w.scale(12.0/64)),eye.cross(flat).normalize().scale(30.47619/32*pulse),0,1);
            super.render(m,yaw,partial,pose,buf,light);
        }
    }

    public static final class Bolt extends EntityRenderer<OutlandsChimeraEnergyBolt> {
        private static final ResourceLocation TEX=texture("fx/energy_bolt_flight");private static final RenderType TYPE=RenderType.entityTranslucentEmissive(TEX,false);
        public Bolt(EntityRendererProvider.Context ctx){super(ctx);}
        @Override public ResourceLocation getTextureLocation(OutlandsChimeraEnergyBolt bolt){return TEX;}
        @Override public void render(OutlandsChimeraEnergyBolt bolt,float yaw,float partial,PoseStack pose,MultiBufferSource buf,int light){
            int f=(int)((bolt.tickCount+partial)*1.6)%8;Vec3 dir=bolt.getDeltaMovement().normalize();
            Vec3 eye=entityRenderDispatcher.camera.getPosition().subtract(bolt.getPosition(partial)).normalize();Vec3 side=dir.subtract(eye.scale(eye.dot(dir))).normalize();
            if(side.lengthSqr()<.01){Vector3f r=entityRenderDispatcher.cameraOrientation().transform(new Vector3f(1,0,0));side=new Vec3(r.x,r.y,r.z);}
            Vec3 h=eye.cross(side).normalize().scale(.45);vertices(pose.last(),buf.getBuffer(TYPE),side.scale(-1.40),side.scale(.76),h,f/8f,(f+1)/8f,0,1);
            super.render(bolt,yaw,partial,pose,buf,light);}
    }
}

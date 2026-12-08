package com.mint.goetyoutlands.client.renderer;

import com.mint.goetyoutlands.common.entity.OutlandsChimeraSlamWave;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/** Impacts are spawned by the authoritative collision, independently of the shooter's animation. */
public final class OutlandsChimeraParticle extends TextureSheetParticle {
    public enum Kind {
        ENERGY(14,2.65f,2.65f,.5f,false),
        ARM(OutlandsChimeraSlamWave.FRAMES,OutlandsChimeraSlamWave.FOOT_HALF_SIZE),
        QUAD(OutlandsChimeraSlamWave.FRAMES,OutlandsChimeraSlamWave.QUAD_HALF_SIZE), CHIP(1,.2025f,.108f,.5f,false),
        MISSILE_RING(23,84.528304f/32,84.528304f/32,.5f,true), MISSILE_SHARDS(23,49.777784f/32,48f/32,48f/64,false),
        MISSILE_FLASH(10,31.4754f/32,31.4754f/32,51f/64,false);
        final int frames;final float width,height,pivotV;final boolean flat;
        Kind(int frames,float halfSize){this(frames,halfSize,halfSize,.5f,true);}
        boolean slam(){return this==ARM || this==QUAD;}
        Kind(int frames,float width,float height,float pivotV,boolean flat){this.frames=frames;this.width=width;this.height=height;this.pivotV=pivotV;this.flat=flat;}
    }
    private final SpriteSet sprites;
    private final Kind kind;
    private final int frames;
    private double ringYOffset;
    private float ringRadius;
    private OutlandsChimeraParticle(ClientLevel level,double x,double y,double z,double dx,double dy,double dz,SpriteSet sprites,Kind kind){
        super(level,x,y,z);this.sprites=sprites;this.kind=kind;
        frames=kind.frames;lifetime=kind.slam()?OutlandsChimeraSlamWave.LIFETIME:kind==Kind.CHIP?7+random.nextInt(6):frames==23?9:(int)Math.ceil(frames/2.5);
        if(kind==Kind.ENERGY){
            lifetime=14;
            var viewer=net.minecraft.client.Minecraft.getInstance().getCameraEntity();
            if(viewer!=null){
                var start=new net.minecraft.world.phys.Vec3(x,y+.06,z);
                var hit=level.clip(new net.minecraft.world.level.ClipContext(start,start.add(0,-3.06,0),
                        net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,viewer));
                if(hit.getType()!=net.minecraft.world.phys.HitResult.Type.MISS && !hit.isInside() && hit.getDirection()==net.minecraft.core.Direction.UP){
                    double height=y-hit.getLocation().y;ringYOffset=.035-height;
                    ringRadius=(float)Math.sqrt(Math.max(0,9-height*height));
                }
            }
        }
        quadSize=kind.width;
        hasPhysics=kind==Kind.CHIP;setSize(quadSize*2,kind.flat?.15f:kind.height*2);
        if(kind==Kind.CHIP){xd=dx;yd=Math.abs(dy)+.06;zd=dz;gravity=.22f;}setSprite(sprites.get(0,Math.max(1,frames-1)));
    }
    public static ParticleProvider<SimpleParticleType> provider(SpriteSet s,Kind k){return (type,level,x,y,z,dx,dy,dz)->new OutlandsChimeraParticle(level,x,y,z,dx,dy,dz,s,k);}
    @Override public void render(VertexConsumer out,Camera camera,float partial){int frame=kind.slam()?OutlandsChimeraSlamWave.frame(age+partial):Math.min(frames-1,(int)((age+partial)*2.5f));
        setSprite(sprites.get(frame,Math.max(1,frames-1)));
        if(kind==Kind.CHIP)alpha=Math.min(1,(lifetime-age-partial)*.3f);
        if(kind==Kind.ENERGY){
            float progress=Math.min(1,(age+partial)/20f);
            setSprite(sprites.get(Math.min(13,(int)(age+partial)),14));
            billboard(out,camera,partial,kind.width,kind.height,.5f,.75f);
            if(ringRadius>0 && progress<.48f){
                setSprite(sprites.get(14,14));
                float remaining=1-progress/.48f;
                drawImpactRing(out,camera,ringRadius,.85f*Math.min(1,remaining*1.6f));
                if(progress>0 && progress<.16f){
                    float u=progress/.16f;
                    drawImpactRing(out,camera,ringRadius*(1-(1-u)*(1-u)),.75f*(1-u));
                }
            }
            return;
        }
        if(!kind.flat){billboard(out,camera,partial,kind.width,kind.height,.5f,kind.pivotV);return;}
        var eye=camera.getPosition();double px=Mth.lerp(partial,xo,x)-eye.x,py=Mth.lerp(partial,yo,y)-eye.y,pz=Mth.lerp(partial,zo,z)-eye.z;
        float r=quadSize;vertex(out,px-r,py,pz-r,getU0(),getV0());vertex(out,px-r,py,pz+r,getU0(),getV1());
        vertex(out,px+r,py,pz+r,getU1(),getV1());vertex(out,px+r,py,pz-r,getU1(),getV0());}
    private void billboard(VertexConsumer out,Camera cam,float pt,float halfW,float halfH,float pivotU,float pivotV){
        var center=cam.getPosition();double x=Mth.lerp(pt,xo,this.x)-center.x,y=Mth.lerp(pt,yo,this.y)-center.y,z=Mth.lerp(pt,zo,this.z)-center.z;
        var right=cam.getLeftVector();var up=cam.getUpVector();
        for(int k=0;k<4;k++){boolean left=k<2,top=k==0||k==3;float dx=((left?0:1)-pivotU)*2*halfW,dy=(pivotV-(top?0:1))*2*halfH;
            out.vertex(x+dx*right.x()+dy*up.x(),y+dx*right.y()+dy*up.y(),z+dx*right.z()+dy*up.z()).uv(left?getU0():getU1(),top?getV0():getV1())
                    .color(1f,1f,1f,alpha).uv2(LightTexture.FULL_BRIGHT).endVertex();}
    }
    private void drawImpactRing(VertexConsumer out,Camera camera,float radius,float opacity){
        var eye=camera.getPosition();double px=x-eye.x,py=y+ringYOffset-eye.y,pz=z-eye.z;
        ringVertex(out,px-radius,py,pz-radius,getU0(),getV0(),opacity);
        ringVertex(out,px-radius,py,pz+radius,getU0(),getV1(),opacity);
        ringVertex(out,px+radius,py,pz+radius,getU1(),getV1(),opacity);
        ringVertex(out,px+radius,py,pz-radius,getU1(),getV0(),opacity);
    }
    private static void ringVertex(VertexConsumer out,double x,double y,double z,float u,float v,float opacity){
        out.vertex(x,y,z).uv(u,v).color(1f,1f,1f,opacity).uv2(LightTexture.FULL_BRIGHT).endVertex();
    }
    private static void vertex(VertexConsumer out,double x,double y,double z,float u,float v){out.vertex(x,y,z).uv(u,v).color(1f,1f,1f,1f).uv2(LightTexture.FULL_BRIGHT).endVertex();}
    @Override protected int getLightColor(float partial){return LightTexture.FULL_BRIGHT;}
    @Override public ParticleRenderType getRenderType(){return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;}
}

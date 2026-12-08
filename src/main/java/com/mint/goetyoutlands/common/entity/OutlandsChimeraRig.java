package com.mint.goetyoutlands.common.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** BB5 editor axes, bind pivots in pixels. The exact same pose drives the mesh and server sockets. */
public final class OutlandsChimeraRig {
    private record Bone(String name,int parent,float x,float y,float z,float rx,float ry,float rz) {}
    private record Anchor(int bone,float x,float y,float z) {}
    private record Track(float[] keys,byte[] interpolation) {
        void apply(float time,float[] dst,int offset){
            int last=interpolation.length-1,lo=0,hi=last;
            while(lo<hi){int m=(lo+hi+1)>>>1;if(keys[m*4]<=time)lo=m;else hi=m-1;}
            int a=lo*4,b=Math.min(lo+1,last)*4;
            if(a==b || time<=keys[a] || interpolation[lo]==1){System.arraycopy(keys,a+1,dst,offset,3);return;}
            float t=(time-keys[a])/(keys[b]-keys[a]);
            boolean spline=interpolation[lo]==2 || interpolation[lo+1]==2;
            for(int j=1;j<=3;j++){
                float v=keys[a+j],w=keys[b+j];
                if(!spline)dst[offset+j-1]=Mth.lerp(t,v,w);
                else {
                    // THREE.SplineCurve used by Blockbench repeats the end points.
                    float m0=(w-keys[Math.max(0,a-4)+j])*.5f,m1=(keys[Math.min(last*4,b+4)+j]-v)*.5f;
                    dst[offset+j-1]=v+t*(m0+t*(3*(w-v)-2*m0-m1+t*(2*(v-w)+m0+m1)));
                }
            }
        }
    }
    // Mechanical travel. Armor contact can stop either joint earlier in its current animated pose.
    static final float MAIN_UP=-30, MAIN_DOWN=20, GUN_UP=-20, GUN_DOWN=22;
    public static final int TUBES=16;
    private record Tube(float release,int tick,int mount,int carrier,Vec3 lip,Vec3 tip,Vec3 axis,float[] pulse) {}
    private final Tube[] tubes=new Tube[TUBES];
    private final Bone[] bones;
    private final boolean[] previewFx;
    private final int[] tipSlot;
    private final int[] mirrored;
    private final boolean[] leg,turretTree;
    private final int turretBone;
    private final MountStop mainStop,gunStop;
    // Clockwise in model space, starting at the nose. Distances are blocks per 0.96 s cycle.
    private static final String[] GAITS={"walk","walk_fr","strafe_r","walk_br","walk_back","walk_bl","strafe_l","walk_fl"};
    private static final float[] STRIDES={3,2.5f,2,2.1f,2.2f,2.1f,2,2.5f};
    public static final OutlandsChimeraRig INSTANCE=load();
    private final Track[][] gaits=new Track[8][];
    static final float PIVOT_ARC=18f; // degrees of real chassis travel per tripod cycle
    private record PivotStride(int sector,float blend,float reach) {}
    private final PivotStride[][] pivots;
    static float travelAngle(double dx,double dz,float body){
        return Mth.wrapDegrees((float)Math.toDegrees(Math.atan2(-dx,dz))-body);
    }
    private static float sector(float angle){return Mth.positiveModulo(angle/45f,8f);}
    private static float directionMix(int i,float f){
        if(f==0)return 0;
        double left=STRIDES[i]*Math.sin(f*Math.PI/4),right=STRIDES[(i+1)&7]*Math.sin((1-f)*Math.PI/4);
        return (float)(left/(left+right));
    }
    public static float walkAdvance(double distance){
        return walkAdvance(distance,0);
    }
    static float walkAdvance(double distance,float angle){
        if(distance<.002 || distance>1.5)return 0;
        float s=sector(angle);int i=(int)s;float f=s-i,w=directionMix(i,f);
        return (float)(distance*19.2/strideLength(i,f,w));
    }
    private static double strideLength(int i,float f,float w){
        return (1-w)*STRIDES[i]*Math.cos(f*Math.PI/4)+w*STRIDES[(i+1)&7]*Math.cos((1-f)*Math.PI/4);
    }
    private final Map<String,Track[]> clips=new HashMap<>();
    private final Map<String,Anchor> sockets=new HashMap<>();

    private static OutlandsChimeraRig load(){
        try(InputStream raw=OutlandsChimeraRig.class.getResourceAsStream("/assets/goety_outlands/animations/outlands_chimera.rig.gz");
            DataInputStream in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(Objects.requireNonNull(raw))))){
            return new OutlandsChimeraRig(in);
        }catch(IOException e){throw new UncheckedIOException("Invalid outlands_chimera rig",e);}
    }
    private static Vec3 vector(DataInputStream in)throws IOException{return new Vec3(in.readFloat(),in.readFloat(),in.readFloat());}
    private OutlandsChimeraRig(DataInputStream in)throws IOException{
        if(in.readInt()!=0x4f435232)throw new IOException("wrong rig version");
        bones=new Bone[in.readUnsignedShort()];previewFx=new boolean[bones.length];tipSlot=new int[bones.length];Arrays.fill(tipSlot,-1);
        for(int i=0;i<bones.length;i++){
            String name=in.readUTF();int parent=in.readShort();
            bones[i]=new Bone(name,parent,in.readFloat(),in.readFloat(),in.readFloat(),in.readFloat(),in.readFloat(),in.readFloat());
            previewFx[i]=name.equals("salvo_fx") || name.startsWith("jet_") || parent>=0 && previewFx[parent];
        }
        mirrored=new int[bones.length];leg=new boolean[bones.length];
        Map<String,Integer> byName=new HashMap<>();
        for(int i=0;i<bones.length;i++)byName.put(bones[i].name,i);
        turretBone=byName.get("turret");turretTree=new boolean[bones.length];
        int chassis=byName.get("chassis"),main=byName.get("main_cannon"),gun=byName.get("top_gun_lift");
        Solid[][] solids=readSolids(bones.length,main,gun,chassis,turretBone);
        mainStop=new MountStop(main,chassis,solids[main],solids[chassis]);gunStop=new MountStop(gun,turretBone,solids[gun],solids[turretBone]);
        for(int i=0;i<bones.length;i++){
            String name=bones[i].name;
            turretTree[i]=i==turretBone || bones[i].parent>=0 && turretTree[bones[i].parent];
            leg[i]=name.startsWith("leg_");
            String partner=name;
            if(leg[i] && name.length()>=6){
                char side=name.charAt(5);
                if(side=='l' || side=='r')partner=name.substring(0,5)+(side=='l'?'r':'l')+name.substring(6);
            }
            mirrored[i]=byName.getOrDefault(partner,i);
        }
        for(int n=in.readUnsignedShort();n>0;n--){
            String name=in.readUTF();in.readFloat();Track[] tracks=new Track[bones.length*3];clips.put(name,tracks);
            for(int j=in.readUnsignedShort();j>0;j--){
                int slot=in.readUnsignedShort()*3+in.readUnsignedByte(),count=in.readUnsignedShort();float[] keys=new float[count*4];byte[] modes=new byte[count];
                for(int k=0;k<count;k++){modes[k]=in.readByte();for(int v=0;v<4;v++)keys[k*4+v]=in.readFloat();}tracks[slot]=new Track(keys,modes);
            }
        }
        for(int i=0;i<GAITS.length;i++){
            gaits[i]=clips.get(GAITS[i]);
            if(gaits[i]==null)throw new IOException("missing gait "+GAITS[i]);
        }
        for(int n=in.readUnsignedShort();n>0;n--){String name=in.readUTF();int i=in.readUnsignedShort();Bone b=bones[i];
            sockets.put(name,new Anchor(i,(in.readFloat()-b.x)/16,(in.readFloat()-b.y)/16,(in.readFloat()-b.z)/16));}
        pivots=new PivotStride[2][bones.length];
        for(int i=0;i<bones.length;i++){
            if(!leg[i])continue;
            Bone b=bones[i];
            if(leg[b.parent]){pivots[0][i]=pivots[0][b.parent];pivots[1][i]=pivots[1][b.parent];continue;}
            Anchor foot=sockets.get("arm_impact_"+b.name.substring(4));
            if(foot==null || bones[foot.bone].parent>=0)throw new IOException("missing chassis-space foot contact: "+b.name);
            // At body yaw zero, model forward is -Z. A positive yaw carries this foot along (z,-x) in world space.
            float tangent=travelAngle(foot.z,-foot.x,0);
            for(int sign=0;sign<2;sign++){
                float s=sector(tangent+180*sign);int k=(int)s;float f=s-k,w=directionMix(k,f);
                float reach=(float)(Math.hypot(foot.x,foot.z)*Math.toRadians(PIVOT_ARC)/strideLength(k,f,w));
                pivots[sign][i]=new PivotStride(k,w,Math.min(1f,reach));
            }
        }
        if(in.readUnsignedByte()!=TUBES)throw new IOException("wrong tube count");
        for(int i=0;i<TUBES;i++){
            float release=in.readFloat();int tick=in.readUnsignedByte(),mount=in.readUnsignedShort(),carrier=in.readUnsignedShort();
            Vec3 lip=vector(in),tip=vector(in),axis=vector(in).normalize();float[] pulse=new float[in.readUnsignedShort()*2];
            for(int k=0;k<pulse.length;k++)pulse[k]=in.readFloat();
            tubes[i]=new Tube(release,tick,mount,carrier,lip,tip,axis,pulse);tipSlot[carrier]=i;
        }
    }
    // A mesh cube is an affine image of [-1,1]^3. Its first two quads are opposite faces;
    // their centres and two face edges retain the author's individual cube rotation.
    private static final class Solid {
        final Matrix4f box=new Matrix4f(),inverse=new Matrix4f();
        final float minX,minY,minZ,maxX,maxY,maxZ,skinX,skinY,skinZ;
        Solid(float[] q)throws IOException{
            float ax=(q[8]-q[3])*.5f,ay=(q[9]-q[4])*.5f,az=(q[10]-q[5])*.5f;
            float bx=(q[18]-q[3])*.5f,by=(q[19]-q[4])*.5f,bz=(q[20]-q[5])*.5f;
            float x=(q[3]+q[13])*.5f,y=(q[4]+q[14])*.5f,z=(q[5]+q[15])*.5f;
            float cx=((q[26]+q[36])*.5f-x)*.5f,cy=((q[27]+q[37])*.5f-y)*.5f,cz=((q[28]+q[38])*.5f-z)*.5f;
            x+=cx;y+=cy;z+=cz;box.set(ax,ay,az,0,bx,by,bz,0,cx,cy,cz,0,x,y,z,1);
            if(Math.abs(box.determinant3x3())<1.e-10f)throw new IOException("degenerate mount/armor cube");
            box.invertAffine(inverse);
            float hx=extentX(box),hy=extentY(box),hz=extentZ(box);minX=x-hx;maxX=x+hx;minY=y-hy;maxY=y+hy;minZ=z-hz;maxZ=z+hz;
            skinX=SKIN*extentX(inverse);skinY=SKIN*extentY(inverse);skinZ=SKIN*extentZ(inverse);
        }
    }
    private static final float SKIN=.00025f, STOP_PRECISION=.05f; // blocks, degrees
    private static final float SEAT_PER_DEGREE=1f/256; // blocks: one model pixel of seating admits 16 degrees
    private static float extentX(Matrix4f m){return Math.abs(m.m00())+Math.abs(m.m10())+Math.abs(m.m20());}
    private static float extentY(Matrix4f m){return Math.abs(m.m01())+Math.abs(m.m11())+Math.abs(m.m21());}
    private static float extentZ(Matrix4f m){return Math.abs(m.m02())+Math.abs(m.m12())+Math.abs(m.m22());}
    private record MountStop(int joint,int armor,Solid[] moving,Solid[] plates) {}
    private static Solid[][] readSolids(int count,int main,int gun,int chassis,int turret)throws IOException{
        Solid[][] groups=new Solid[count][];
        try(InputStream raw=OutlandsChimeraRig.class.getResourceAsStream("/assets/goety_outlands/geo/outlands_chimera.mesh.gz");
            DataInputStream mesh=new DataInputStream(new BufferedInputStream(new GZIPInputStream(Objects.requireNonNull(raw))))){
            if(mesh.readInt()!=0x4f434732 || mesh.readUnsignedShort()!=count)throw new IOException("wrong mount mesh");
            float[] faces=new float[46];int last=Math.max(Math.max(main,gun),Math.max(chassis,turret));
            for(int i=0;i<=last;i++){
                int n=mesh.readUnsignedShort();
                if(i!=main && i!=gun && i!=chassis && i!=turret){mesh.skipNBytes(n*23L*4);continue;}
                if(n==0 || n%6!=0)throw new IOException("incomplete mount/armor mesh at bone "+i);
                Solid[] solids=groups[i]=new Solid[n/6];
                for(int k=0;k<solids.length;k++){
                    for(int j=0;j<faces.length;j++)faces[j]=mesh.readFloat();
                    solids[k]=new Solid(faces);mesh.skipNBytes(4*23L*4);
                }
                Arrays.sort(solids,Comparator.comparingDouble(s->s.minX));
            }
        }
        return groups;
    }

    /** Sweeps only the additive aiming angle; the authored pose, including embedded piston joints, is the reference.
     * Work in the armor bone's space: yaws, chassis tilt and the lift animation must not be counted twice. */
    private static final class PitchSweep {
        private final Matrix4f hinge=new Matrix4f(),rotation=new Matrix4f(),middle=new Matrix4f(),local=new Matrix4f();
        private final Matrix4f plateHinge=new Matrix4f(),trial=new Matrix4f();
        private float rateX,rateY,rateZ;
        private Solid plate;
        float limit(MountStop stop,Matrix4f armor,Matrix4f joint,float requested,float rz,float ry,float rx,float[] channels){
            if(requested==0)return 0;
            armor.invertAffine(hinge).mulAffine(joint);
            rotation.rotationZYX(rz,ry,rx).scale(channels[6],channels[7],channels[8]);
            middle.set(hinge).rotateX(-requested*.5f*Mth.DEG_TO_RAD);
            float halfArc=Math.abs(requested)*.5f*Mth.DEG_TO_RAD,best=requested;
            for(Solid moving:stop.moving){
                rotation.mulAffine(moving.box,local);
                float y=Math.abs(local.m31())+extentY(local),z=Math.abs(local.m32())+extentZ(local);
                float radius=(float)Math.sqrt(y*y+z*z); // bounds travel about the X hinge, not distance from the chassis
                middle.mulAffine(local,trial);float arc=radius*halfArc;
                float hx=extentX(trial)+SKIN+arc*(Math.abs(hinge.m10())+Math.abs(hinge.m20()));
                float hy=extentY(trial)+SKIN+arc*(Math.abs(hinge.m11())+Math.abs(hinge.m21()));
                float hz=extentZ(trial)+SKIN+arc*(Math.abs(hinge.m12())+Math.abs(hinge.m22()));
                best=againstPlates(stop.plates,trial.m30(),trial.m31(),trial.m32(),hx,hy,hz,radius,best);
                if(best==0)break;
            }
            return best;
        }
        private float againstPlates(Solid[] plates,float x,float y,float z,float hx,float hy,float hz,float radius,float best){
            for(Solid p:plates){
                if(p.minX>x+hx)break;
                if(p.maxX<x-hx || p.minY>y+hy || p.maxY<y-hy || p.minZ>z+hz || p.maxZ<z-hz)continue;
                p.inverse.mulAffine(hinge,plateHinge);plateHinge.mulAffine(local,trial);
                // A seated joint may travel in its socket. Feather that allowance to zero at its rim:
                // merely touching at rest must not switch an entire pair from a hard stop to full travel.
                if(!apart(trial,.99999f,.99999f,.99999f)){
                    best=seatedTravel(p,best);if(best==0)break;continue;
                }
                plate=p;
                rateX=radius*(Math.abs(plateHinge.m10())+Math.abs(plateHinge.m20()));
                rateY=radius*(Math.abs(plateHinge.m11())+Math.abs(plateHinge.m21()));
                rateZ=radius*(Math.abs(plateHinge.m12())+Math.abs(plateHinge.m22()));
                best=firstContact(0,best);if(best==0)break;
            }
            return best;
        }
        private float seatedTravel(Solid p,float best){
            float lo=0,hi=Math.abs(best);
            if(seated(p,hi))return best;
            while(hi-lo>STOP_PRECISION){float mid=(lo+hi)*.5f;if(seated(p,mid))lo=mid;else hi=mid;}
            return Math.copySign(lo,best);
        }
        private boolean seated(Solid p,float angle){
            float depth=angle*(SEAT_PER_DEGREE/SKIN);
            return !apart(trial,Math.max(0,1-depth*p.skinX),Math.max(0,1-depth*p.skinY),Math.max(0,1-depth*p.skinZ));
        }
        // At the midpoint, pad the plate by an upper bound on the travel of ANY barrel vertex over the interval.
        // Only subdivide an ambiguous interval; certify the near half first so a thin plate cannot be skipped.
        private float firstContact(float lo,float hi){
            float mid=(lo+hi)*.5f,half=Math.abs(hi-lo)*.5f*Mth.DEG_TO_RAD;
            trial.set(plateHinge).rotateX(-mid*Mth.DEG_TO_RAD).mulAffine(local);
            if(apart(trial,1+plate.skinX+half*rateX,1+plate.skinY+half*rateY,1+plate.skinZ+half*rateZ))return hi;
            if(Math.abs(hi-lo)<=STOP_PRECISION)return lo;
            float before=firstContact(lo,mid);return before==mid?firstContact(mid,hi):before;
        }
        // Separating axes of a transformed cube and an axis-aligned plate. Works for rotated and scaled bones.
        private static boolean apart(Matrix4f m,float x,float y,float z){
            if(Math.abs(m.m30())>x+extentX(m) || Math.abs(m.m31())>y+extentY(m) || Math.abs(m.m32())>z+extentZ(m))return true;
            float a=m.m00(),b=m.m01(),c=m.m02(),d=m.m10(),e=m.m11(),f=m.m12(),g=m.m20(),h=m.m21(),i=m.m22();
            return gap(m,x,y,z,b*f-c*e,c*d-a*f,a*e-b*d) || gap(m,x,y,z,e*i-f*h,f*g-d*i,d*h-e*g)
                    || gap(m,x,y,z,h*c-i*b,i*a-g*c,g*b-h*a) || edgeGap(m,x,y,z,a,b,c) || edgeGap(m,x,y,z,d,e,f) || edgeGap(m,x,y,z,g,h,i);
        }
        private static boolean edgeGap(Matrix4f m,float x,float y,float z,float a,float b,float c){
            return gap(m,x,y,z,0,-c,b) || gap(m,x,y,z,c,0,-a) || gap(m,x,y,z,-b,a,0);
        }
        private static boolean gap(Matrix4f m,float x,float y,float z,float a,float b,float c){
            float offset=Math.abs(a*m.m30()+b*m.m31()+c*m.m32());
            return offset>x*Math.abs(a)+y*Math.abs(b)+z*Math.abs(c)+Math.abs(a*m.m00()+b*m.m01()+c*m.m02())
                    +Math.abs(a*m.m10()+b*m.m11()+c*m.m12())+Math.abs(a*m.m20()+b*m.m21()+c*m.m22());
        }
    }

    public int size(){return bones.length;}
    Pose mountPose(){return new Pose(1+Math.max(mainStop.joint,Math.max(gunStop.joint,sockets.get("turret_pivot").bone)));}
    private static boolean holdsDeployPosition(String bone,OutlandsChimera.Action action){
        return bone.equals("top_gun_lift") || action.footImpact==null && bone.endsWith("_spikes");
    }
    public int releaseTick(int i){return tubes[i].tick;}
    public float releaseSeconds(int i){return tubes[i].release;}
    public int tipBone(int i){return tubes[i].carrier;}
    public Vec3 tipAxis(int i){return tubes[i].axis;}
    public float exhaust(int i,float seconds){
        // The final zero is the preview's example collision, not a timer for the live projectile.
        float[] keys=tubes[i].pulse;int last=keys.length/2-2,lo=0,hi=last;
        while(lo<hi){int mid=(lo+hi+1)>>>1;if(keys[mid*2]<=seconds)lo=mid;else hi=mid-1;}
        int p=lo*2;if(lo==last)return keys[p+1];return Mth.lerp(Mth.clamp((seconds-keys[p])/(keys[p+2]-keys[p]),0,1),keys[p+1],keys[p+3]);
    }
    public final class Pose {
        private final Matrix4f[] transforms;
        private final boolean[] visible;
        private final PitchSweep sweep=new PitchSweep();
        private float mainPitch,gunPitch;
        float appliedPitch(String socket){return socket.equals("gun")?gunPitch:mainPitch;}
        private final Vector3f scratch=new Vector3f();
        private final float[] c=new float[9];
        private OutlandsChimera.Action lastAction,lastFrom,lastFoot;
        private float lastFootAge;
        private float lastFromAge,lastWeight,lastHit,lastDeath;
        private boolean lastMirror;
        private final float[] reaction=new float[6], gaitValue=new float[3];
        private float lastGaitAge,lastGaitMix,lastGaitAngle,lastPivotPhase,lastPivotMix,dirMix;
        private Track[] gaitA,gaitB;
        private final float[] otherDirection=new float[3];
        private final float[] previous=new float[9];
        private float lastAge,lastBody,lastYaw,lastPitch;
        public Pose(){this(bones.length);}
        private Pose(int count){transforms=new Matrix4f[count];visible=new boolean[count];Arrays.setAll(transforms,i->new Matrix4f());}
        float acquisitionWeight(float ticks){
            Track track=clips.get("target_acquire")[turretBone*3+1];
            track.apply(ticks*.05f,reaction,0);
            return reaction[1]/track.keys[track.keys.length-2];
        }
        public Matrix4f bone(int i){return transforms[i];}
        public boolean visible(int i){return visible[i];}
        private Vec3 transformed(int i,double x,double y,double z,boolean direction){
            scratch.set((float)x,(float)y,(float)z);
            if(direction)transforms[i].transformDirection(scratch).normalize();else transforms[i].transformPosition(scratch);
            return new Vec3(scratch.x,scratch.y,scratch.z);
        }
        public Vec3 socket(String name){Anchor a=sockets.get(name);return transformed(a.bone,a.x,a.y,a.z,false);}
        Vec3 hinge(String name){return transformed(sockets.get(name).bone,0,0,0,false);}
        public Vec3 right(String name){return transformed(sockets.get(name).bone,1,0,0,true);}
        public Vec3 forward(String name){return transformed(sockets.get(name).bone,0,0,-1,true);}
        public Vec3 tubeLip(int i){Tube t=tubes[i];return transformed(t.mount,t.lip.x,t.lip.y,t.lip.z,false);}
        public Vec3 tubeTip(int i){Tube t=tubes[i];return transformed(t.mount,t.tip.x,t.tip.y,t.tip.z,false);}
        public Vec3 tubeForward(int i){Tube t=tubes[i];return transformed(t.mount,t.axis.x,t.axis.y,t.axis.z,true);}
        public Pose sample(OutlandsChimera.Action action,float age,float body,float yaw,float pitch){
            return sampleVisual(action,age,body,yaw,pitch,null,0,1,-1,false,-1);
        }
        private float clipTime(OutlandsChimera.Action action,float age){
            float sec=age*.05f;
            return switch(action){
                case WALK,CLOSE_WALK -> Mth.positiveModulo(sec,.96f);
                case FOLD -> 1.55f+Math.min(.45f,sec);
                case DEPLOY -> Math.min(.45f,sec);
                case ENERGY -> sec*2.12f;
                case AIM,TURN_AIM -> Mth.positiveModulo(sec,4.8f);
                default -> sec;
            };
        }
        public Pose sampleVisual(OutlandsChimera.Action action,float age,float body,float yaw,float pitch,
                                 OutlandsChimera.Action from,float fromAge,float weight,float hit,boolean mirror,float death){
            return sampleVisual(action,age,body,yaw,pitch,from,fromAge,weight,hit,mirror,death,0,0,0,null,0);
        }
        Pose sampleVisual(OutlandsChimera.Action action,float age,float body,float yaw,float pitch,
                          OutlandsChimera.Action from,float fromAge,float weight,float hit,boolean mirror,float death,
                          float gaitAge,float gaitMix,float gaitAngle,OutlandsChimera.Action foot,float footAge){
            return sampleVisual(action,age,body,yaw,pitch,from,fromAge,weight,hit,mirror,death,gaitAge,gaitMix,gaitAngle,foot,footAge,0,0);
        }
        Pose sampleVisual(OutlandsChimera.Action action,float age,float body,float yaw,float pitch,
                          OutlandsChimera.Action from,float fromAge,float weight,float hit,boolean mirror,float death,
                          float gaitAge,float gaitMix,float gaitAngle,OutlandsChimera.Action foot,float footAge,float pivotPhase,float pivotMix){
            if(pivotPhase==lastPivotPhase && pivotMix==lastPivotMix && foot==lastFoot && footAge==lastFootAge && gaitAngle==lastGaitAngle && gaitAge==lastGaitAge && gaitMix==lastGaitMix && action==lastAction && age==lastAge && body==lastBody && yaw==lastYaw && pitch==lastPitch
                    && from==lastFrom && fromAge==lastFromAge && weight==lastWeight && hit==lastHit && mirror==lastMirror && death==lastDeath)return this;
            lastHit=hit;lastMirror=mirror;lastDeath=death;lastGaitAge=gaitAge;lastGaitMix=gaitMix;
            lastPivotPhase=pivotPhase;lastPivotMix=pivotMix;
            lastGaitAngle=gaitAngle;lastFoot=foot;lastFootAge=footAge;
            float s=sector(gaitAngle);int sector=(int)s;dirMix=directionMix(sector,s-sector);
            gaitA=gaits[sector];gaitB=gaits[(sector+1)&7];
            float walkTime=Mth.positiveModulo(gaitAge*.05f,.96f);
            lastAction=action;lastAge=age;lastBody=body;lastYaw=yaw;lastPitch=pitch;
            lastFrom=from;lastFromAge=fromAge;lastWeight=weight;
            float sec=age*.05f,time=clipTime(action,age),pivotTime=Mth.positiveModulo(pivotPhase*.05f,.96f);
            PivotStride[] pivot=pivots[pivotMix<0?1:0];
            Track[] clip=clips.get(action.clip),deploy=clips.get("deploy"),outgoing=from==null?null:clips.get(from.clip);
            Track[] hitTracks=hit>=0 && death<0?clips.get("hurt"):null;
            Track[] deathTracks=death>=0?clips.get("death"):null;
            float settle=Mth.clamp(death/.22f,0,1);settle=settle*settle*(3-2*settle);
            boolean supportOnly=action.duration>0;
            boolean slam=foot!=null || action.footImpact!=null || action==OutlandsChimera.Action.QUAD;
            Track[] planted=foot==null || foot==action?null:clips.get(foot.clip);
            float plantWeight=foot==null?0:Mth.clamp(Math.min(footAge,foot.duration-footAge)/4f,0,1);
            plantWeight*=plantWeight*(3-2*plantWeight);
            float fromTime=from==null?0:clipTime(from,fromAge);
            for(int i=0;i<transforms.length;i++){
                // The author's preview animates jets, wakes and example impacts as cubes. The game draws them on real contacts and projectiles instead.
                if(previewFx[i])continue;
                Bone b=bones[i];int off=i*3;Arrays.fill(c,0,6,0f);Arrays.fill(c,6,9,1f);
                for(int k=0;k<3;k++){
                    if(action.walking() && gaitChannel(off+k,time,c,k*3,action,b.name,deploy))continue;
                    Track track=clip==null?null:clip[off+k];
                    if(!action.walking() && track!=null)track.apply(time,c,k*3);
                    else if(k==0 && action.deployed && deploy[off]!=null && holdsDeployPosition(b.name,action))deploy[off].apply(.45f,c,0);
                }
                boolean turret=b.name.equals("turret");
                if(action.pivoting() && pivotMix!=0 && leg[i] && foot==null)
                    applyStride(c,off,pivotTime,Math.abs(pivotMix)*pivot[i].reach,action,b.name,deploy,pivot[i]);
                if(turret && (action==OutlandsChimera.Action.AIM || action==OutlandsChimera.Action.TURN_AIM || action==OutlandsChimera.Action.ACQUIRE))c[4]=0;
                if(from!=null){
                    Arrays.fill(previous,0,6,0f);Arrays.fill(previous,6,9,1f);
                    for(int ch=0;ch<3;ch++){
                        if(from.walking() && gaitChannel(off+ch,fromTime,previous,ch*3,from,b.name,deploy))continue;
                        if(!from.walking() && outgoing!=null && outgoing[off+ch]!=null)outgoing[off+ch].apply(fromTime,previous,ch*3);
                        else if(ch==0 && from.deployed && deploy[off]!=null && holdsDeployPosition(b.name,from))deploy[off].apply(.45f,previous,0);
                    }
                    if(turret && (from==OutlandsChimera.Action.TURN_AIM || from==OutlandsChimera.Action.AIM || from==OutlandsChimera.Action.ACQUIRE))previous[4]=0;
                    if(from.pivoting() && pivotMix!=0 && leg[i])
                        applyStride(previous,off,pivotTime,Math.abs(pivotMix)*pivot[i].reach,from,b.name,deploy,pivot[i]);
                    if(from==OutlandsChimera.Action.MISSILE && tipSlot[i]>=0){
                        Arrays.fill(previous,0,6,0f);
                        if(fromAge>=releaseTick(tipSlot[i]) && fromAge*.05f<4.78f)Arrays.fill(previous,6,9,0f);
                    }
                    for(int j=0;j<9;j++)c[j]=j>=3 && j<6?Mth.rotLerp(weight,previous[j],c[j]):Mth.lerp(weight,previous[j],c[j]);
                }
                boolean show=true;
                if(tipSlot[i]>=0 && action==OutlandsChimera.Action.MISSILE){
                    // Never draw a second, pre-baked projectile at the preview's destination. Reload stays attached to its moving turret.
                    Arrays.fill(c,0,6,0f);show=age<releaseTick(tipSlot[i]) || sec>=4.78f;
                }
                // Only locomotor bones use the distance clock. Do not rotate/bob the chassis, racks or sights twice.
                if(gaitMix>0 && leg[i] && !slam)applyStride(c,off,walkTime,gaitMix,action,b.name,deploy,null);
                // The foot owns the chassis and the legs; the upper mount inherits that chassis transform exactly once.
                if(planted!=null && !turretTree[i] && plantWeight>0){
                    for(int ch=0;ch<3;ch++){
                        Track tr=planted[off+ch];
                        if(tr!=null)tr.apply(footAge*.05f,previous,ch*3);
                        else Arrays.fill(previous,ch*3,ch*3+3,ch==2?1f:0f);
                    }
                    for(int j=0;j<9;j++)c[j]=j>=3 && j<6?Mth.rotLerp(plantWeight,c[j],previous[j]):Mth.lerp(plantWeight,c[j],previous[j]);
                }
                // Let active shot sockets and slam contacts stay on their gameplay trajectories.
                if(hitTracks!=null && !slam && (!supportOnly || leg[i])){
                    int source=(mirror?mirrored[i]:i)*3;
                    for(int ch=0;ch<2;ch++){
                        Track tr=hitTracks[source+ch];if(tr==null)continue;
                        tr.apply(hit,reaction,ch*3);
                        for(int axis=0;axis<3;axis++){
                            boolean invert=mirror && (ch==0?axis==0:axis!=0);
                            int field=ch*3+axis;c[field]+=invert?-reaction[field]:reaction[field];
                        }
                    }
                }
                if(deathTracks!=null){
                    for(int ch=0;ch<3;ch++){
                        Track tr=deathTracks[off+ch];
                        if(tr==null)Arrays.fill(previous,0,3,ch==2?1f:0f);
                        else tr.apply(death,previous,0);
                        // The death clip starts in bind pose. Fade the old pose as an offset so the initial impact plays at full strength.
                        for(int axis=0;axis<3;axis++){
                            int field=ch*3+axis;
                            c[field]=previous[axis]+(1-settle)*(c[field]-(ch==2?1f:0f));
                        }
                    }
                }
                visible[i]=show && Math.abs(c[6]*c[7]*c[8])>1.e-9f;
                Matrix4f m=transforms[i];float x=b.x,y=b.y,z=b.z;
                if(b.parent<0)m.rotationY((180-body)*Mth.DEG_TO_RAD);
                else{Bone p=bones[b.parent];x-=p.x;y-=p.y;z-=p.z;m.set(transforms[b.parent]);}
                m.translate((x+c[0])/16,(y+c[1])/16,(z+c[2])/16);
                float rz=(b.rz+c[5])*Mth.DEG_TO_RAD,ry=(b.ry+c[4])*Mth.DEG_TO_RAD,rx=(b.rx+c[3])*Mth.DEG_TO_RAD;
                if(turret)m.rotateY((body-yaw)*Mth.DEG_TO_RAD);
                else if(i==mainStop.joint || i==gunStop.joint){
                    boolean main=i==mainStop.joint;MountStop stop=main?mainStop:gunStop;
                    float request=Mth.clamp(pitch,main?MAIN_UP:GUN_UP,main?MAIN_DOWN:GUN_DOWN)*(1-settle);
                    float allowed=sweep.limit(stop,transforms[stop.armor],m,request,rz,ry,rx,c);
                    if(main)mainPitch=allowed;else gunPitch=allowed;
                    m.rotateX(-allowed*Mth.DEG_TO_RAD);
                }
                m.rotateZYX(rz,ry,rx);
                if(c[6]!=1 || c[7]!=1 || c[8]!=1)m.scale(c[6],c[7],c[8]);
            }
            return this;
        }
        private boolean gaitChannel(int slot,float time,float[] dst,int start,OutlandsChimera.Action action,String name,Track[] deploy){
            return gaitChannel(slot,time,dst,start,action,name,deploy,null);
        }
        private boolean gaitChannel(int slot,float time,float[] dst,int start,OutlandsChimera.Action action,String name,Track[] deploy,PivotStride pivot){
            Track a=(pivot==null?gaitA:gaits[pivot.sector])[slot],b=(pivot==null?gaitB:gaits[(pivot.sector+1)&7])[slot];
            float dirMix=pivot==null?this.dirMix:pivot.blend;
            if(a==null && (dirMix==0 || b==null))return false;
            int ch=slot%3;
            Track fallback=ch==0 && action.deployed && holdsDeployPosition(name,action)?deploy[slot]:null;
            if(a!=null)a.apply(time,dst,start);
            else if(fallback!=null)fallback.apply(.45f,dst,start);
            else Arrays.fill(dst,start,start+3,ch==2?1f:0f);
            if(dirMix==0)return true;
            if(b!=null)b.apply(time,otherDirection,0);
            else if(fallback!=null)fallback.apply(.45f,otherDirection,0);
            else Arrays.fill(otherDirection,ch==2?1f:0f);
            for(int j=0;j<3;j++)dst[start+j]=ch==1?Mth.rotLerp(dirMix,dst[start+j],otherDirection[j]):Mth.lerp(dirMix,dst[start+j],otherDirection[j]);
            return true;
        }
        private void applyStride(float[] dst,int offset,float time,float mix,OutlandsChimera.Action action,String name,Track[] deploy,PivotStride pivot){
            for(int ch=0;ch<2;ch++){
                if(!gaitChannel(offset+ch,time,gaitValue,0,action,name,deploy,pivot))continue;
                for(int k=0;k<3;k++){
                    int i=3*ch+k;dst[i]=ch==1?Mth.rotLerp(mix,dst[i],gaitValue[k]):Mth.lerp(mix,dst[i],gaitValue[k]);
                }
            }
        }
    }
}

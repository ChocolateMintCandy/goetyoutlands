package com.mint.goetyoutlands.client.model;

import com.mint.goetyoutlands.common.entity.OutlandsChimeraRig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.io.*;
import java.util.zip.GZIPInputStream;

/** Pre-baked box geometry in bind-bone space, with the author's UVs and individual cube rotations. */
public final class OutlandsChimeraModel {
    private static final int MAX_UNCOMPRESSED_BYTES = 4 * 1024 * 1024;
    private static final int MAX_TOTAL_FACES = 32_768;
    private final float[][] faces;
    private final Matrix4f matrix=new Matrix4f();
    private final Matrix3f normal=new Matrix3f(),localNormal=new Matrix3f();
    public OutlandsChimeraModel(ResourceManager resources){
        var mesh=ResourceLocation.fromNamespaceAndPath("goety_outlands","geo/outlands_chimera.mesh.gz");
        try(var in=new DataInputStream(new BufferedInputStream(new BoundedInputStream(new GZIPInputStream(resources.open(mesh)),MAX_UNCOMPRESSED_BYTES)))){
            if(in.readInt()!=0x4f434732)throw new IOException("wrong mesh version");
            faces=new float[in.readUnsignedShort()][];
            if(faces.length!=OutlandsChimeraRig.INSTANCE.size())throw new IOException("mesh/rig mismatch");
            int totalFaces=0;
            for(int i=0;i<faces.length;i++){
                int faceCount=in.readUnsignedShort();
                totalFaces+=faceCount;
                if(totalFaces>MAX_TOTAL_FACES)throw new IOException("mesh exceeds face budget");
                float[] data=faces[i]=new float[faceCount*23];
                for(int k=0;k<data.length;k++){
                    float value=in.readFloat();
                    if(!Float.isFinite(value))throw new IOException("non-finite mesh vertex");
                    data[k]=value;
                }
            }
        }catch(IOException ex){throw new UncheckedIOException(mesh.toString(),ex);}
    }
    private static final class BoundedInputStream extends FilterInputStream {
        private final long limit;
        private long count;
        BoundedInputStream(InputStream in, long limit) {
            super(in);
            this.limit = limit;
        }
        @Override
        public int read() throws IOException {
            int b = in.read();
            if (b >= 0) advance(1);
            return b;
        }
        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (len < 0) return in.read(b, off, len);
            if (len == 0) return 0;
            long remaining = limit - count;
            int toRead = remaining <= 0 ? 1 : (int) Math.min(len, remaining + 1);
            int n = in.read(b, off, toRead);
            if (n > 0) advance(n);
            return n;
        }
        @Override
        public long skip(long n) throws IOException {
            if (n <= 0) return 0;
            long remaining = limit - count;
            long toSkip = remaining <= 0 ? 1 : Math.min(n, remaining + 1);
            long skipped = in.skip(toSkip);
            if (skipped > 0) advance(skipped);
            return skipped;
        }
        private void advance(long delta) throws IOException {
            count += delta;
            if (count > limit) throw new IOException("mesh exceeds byte budget");
        }
    }
    public void draw(OutlandsChimeraRig.Pose pose, PoseStack.Pose view, VertexConsumer out,int light,int overlay){
        for(int i=0;i<faces.length;i++){
            if(!pose.visible(i) || faces[i].length==0)continue;
            matrix.set(view.pose()).mul(pose.bone(i));normal.set(view.normal()).mul(pose.bone(i).normal(localNormal));
            emit(faces[i],out,light,overlay);
        }
    }
    /** The projectile reuses the actual tip's mesh and UVs, without the carrier's preview flight. */
    public void drawTip(int slot,PoseStack.Pose view,VertexConsumer out,int light){
        matrix.set(view.pose());normal.set(view.normal());emit(faces[OutlandsChimeraRig.INSTANCE.tipBone(slot)],out,light,net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
    }
    private void emit(float[] data,VertexConsumer out,int light,int overlay){
        for(int p=0;p<data.length;){float nx=data[p++],ny=data[p++],nz=data[p++];
            for(int v=0;v<4;v++,p+=5)out.vertex(matrix,data[p],data[p+1],data[p+2]).color(255,255,255,255)
                    .uv(data[p+3],data[p+4]).overlayCoords(overlay).uv2(light).normal(normal,nx,ny,nz).endVertex();}
    }
}

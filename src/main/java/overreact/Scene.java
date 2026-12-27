package overreact;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import static java.lang.Math.*;
import static overreact.Settings.Option.*;

/** Orthographic, depth-tested studio. Mesh data and animation are shared with WorldEffects. */
final class Scene implements Motion.Sink, Art.Drawer {
    final int width, height;
    final int[] pixels;
    private final float[] depth;
    private final List<Motion.Part> parts=new ArrayList<>();
    private double cos,sin,zoom,shadow;
    private Settings config;
    private Settings.Reaction reaction;
    private Art.Image skin;
    private boolean head;
    private boolean painting;
    private boolean recolor;
    private static final Art.Image STONE=stone();

    Scene(int w,int h) {
        width=w;
        height=h;
        pixels=new int[w*h];
        depth=new float[w*h];
    }

    private static Art.Image stone() {
        int[] stone=new int[64*64];
        for (int y=0;y<64;y++) for (int x=0;x<64;x++) {
            int value=72+((x*13+y*71+x*y*3)%17);
            if (y<4) value+=40;
            if (y>=54) value-=20;
            if (x==0 || y==63) value=30;
            stone[y*64+x]=0xff000000|value<<16|(value+2)<<8|value+9;
        }
        return new Art.Image(64,64,stone);
    }

    void render(Motion motion,long now,Settings settings,Art.Image player,boolean slim,double yaw,double magnification) {
        config=settings;
        reaction=motion.start().reaction();
        skin=player;
        cos=cos(yaw);
        sin=sin(yaw);
        zoom=min(width/1.88,height/3.38)*magnification;
        shadow=0;
        parts.clear();
        motion.frame(now,settings,this);
        Arrays.fill(depth,Float.NEGATIVE_INFINITY);
        Arrays.fill(pixels,0);
        painting=false;
        head=false;
        pedestal();
        if (skin!=null) {
            int arm=slim?3:4;
            limb(0,-.625f,8,12,4,16,16,16,32);
            limb(-(8+arm)/32f,-.625f,arm,12,4,40,16,40,32);
            limb((8+arm)/32f,-.625f,arm,12,4,32,48,48,48);
            limb(-.125f,-1.375f,4,12,4,0,16,0,32);
            limb(.125f,-1.375f,4,12,4,16,48,0,48);
            head=true;
            limb(0,0,8,8,8,0,0,32,0);
        }
        head=false;
        painting=true;
        for (var part:parts) Art.draw(config,reaction,part,this);
    }

    public void draw(Motion.Part part) { parts.add(part); }
    public void shadow(double strength) { shadow=strength; }

    private void pedestal() {
        Art.Image saved=skin;
        skin=STONE;
        Skins.cube(this::face,0,-1.895f,0,22,4,22,0,0,0);
        Skins.cube(this::face,0,-1.79f,0,24,1,24,0,0,0);
        skin=saved;
    }
    private void limb(float x,float y,int w,int h,int d,int u,int v,int outerU,int outerV) {
        Skins.cube(this::face,x,y,0,w,h,d,0,u,v);
        Skins.cube(this::face,x,y,0,w,h,d,head?.03125f:.015625f,outerU,outerV);
    }

    private record Vertex(double x,double y,double z,double u,double v,double light,double shade) {}
    private Vertex project(double x,double y,double z,double u,double v,double light) {
        double rotated=x*sin+z*cos;
        return new Vertex(width*.5+(x*cos-z*sin)*zoom, height*.5-(y+.65-rotated*.19)*zoom,
                rotated+y*.19,u,v,light,head?Skins.shade(y,shadow):0);
    }
    private void face(float[] corners,int u,int v,int w,int h,boolean flip) {
        Vertex[] p=new Vertex[4];
        double nx=(corners[4]-corners[1])*(corners[8]-corners[5])-(corners[5]-corners[2])*(corners[7]-corners[4]);
        double ny=(corners[5]-corners[2])*(corners[6]-corners[3])-(corners[3]-corners[0])*(corners[8]-corners[5]);
        double nz=(corners[3]-corners[0])*(corners[7]-corners[4])-(corners[4]-corners[1])*(corners[6]-corners[3]);
        double light=ny>0 ? 1.15 : .84+.13*(nx*sin+nz*cos)/sqrt(nx*nx+ny*ny+nz*nz);
        for (int i=0;i<4;i++) {
            int k=i*3;
            p[i]=project(corners[k],corners[k+1],corners[k+2],(u+(i>=2?w:0))/64.,
                    (v+((i==1||i==2)^flip?h:0))/64.,light);
        }
        triangle(p[0],p[1],p[2],skin,0xffffffff);
        triangle(p[0],p[2],p[3],skin,0xffffffff);
    }

    public void layer(Motion.Part part,Art.Mesh mesh,String texture,double size,double thickness,int color) {
        double c=cos(part.roll()),s=sin(part.roll()),cy=cos(part.yaw()),sy=sin(part.yaw());
        float[] data=mesh.vertices();
        Vertex[] vertices=new Vertex[data.length/6];
        for (int i=0;i<vertices.length;i++) {
            int k=i*6;
            double x=data[k]*part.width()*size, y=data[k+1]*part.height()*size;
            double z=data[k+2]*min(part.width(),part.height())*thickness;
            double nx=data[k+3],ny=data[k+4],nz=data[k+5];
            double facing=nx*sy+nz*cy;
            double lighting=.77+.23*max(0,facing)+.23*ny-.15*nx;
            if (config.on(GLOSS)) lighting+=.58*pow(max(0,ny*.68+facing*.73),10);
            if (!config.on(LIGHT) || thickness==0) lighting=1;
            double dx=x*cy+z*sy;
            vertices[i]=project(part.x()+dx*c-y*s,part.y()+dx*s+y*c,part.z()+z*cy-x*sy,
                    data[k]+.5,.5-data[k+1],lighting);
        }
        short[] indices=mesh.indices();
        Art.Image image=Art.images.get(texture);
        recolor=texture.endsWith("_face");
        for (int i=0;i<indices.length;i+=3) {
            triangle(vertices[indices[i]],vertices[indices[i+1]],vertices[indices[i+2]],image,color|0xffffff);
        }
    }

    private void triangle(Vertex a,Vertex b,Vertex c,Art.Image image,int tint) {
        double abx=b.x-a.x,aby=b.y-a.y,acx=c.x-a.x,acy=c.y-a.y;
        double area=abx*acy-aby*acx;
        if (area>=-.00001) return;
        int left=max(0,(int)floor(min(a.x,min(b.x,c.x))));
        int right=min(width,(int)ceil(max(a.x,max(b.x,c.x))));
        int top=max(0,(int)floor(min(a.y,min(b.y,c.y))));
        int bottom=min(height,(int)ceil(max(a.y,max(b.y,c.y))));
        for (int y=top;y<bottom;y++) for (int x=left;x<right;x++) {
            double px=x+.5-a.x,py=y+.5-a.y;
            double v=(px*acy-py*acx)/area,w=(py*abx-px*aby)/area,u=1-v-w;
            if (u<0 || v<0 || w<0) continue;
            int index=y*width+x;
            double z=u*a.z+v*b.z+w*c.z;
            if (z<depth[index]) continue;
            int rgb=image.sample(u*a.u+v*b.u+w*c.u,u*a.v+v*b.v+w*c.v);
            int alpha=(rgb>>>24)*(tint>>>24)/255;
            if (alpha==0) continue;
            double light=u*a.light+v*b.light+w*c.light;
            double shade=u*a.shade+v*b.shade+w*c.shade;
            if (painting && recolor) rgb=Art.recolor(rgb,config,reaction);
            int old=pixels[index], output=0;
            int outAlpha=alpha+(old>>>24)*(255-alpha)/255;
            for (int shift=0;shift<=16;shift+=8) {
                int channel=(rgb>>shift)&255;
                int value=(int)(channel*light*((tint>>shift)&255)/255);
                value=(int)(min(255,value)*(1-shade)+((0x191334>>shift)&255)*shade);
                int composite=(value*alpha+((old>>shift)&255)*(old>>>24)*(255-alpha)/255)/outAlpha;
                output|=composite<<shift;
            }
            pixels[index]=outAlpha<<24|output;
            depth[index]=(float)z;
        }
    }
}

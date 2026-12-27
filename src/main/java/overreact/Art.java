package overreact;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import static overreact.Settings.Option.*;
import overreact.Settings.Reaction;

final class Art {
    record Image(int width, int height, int[] pixels) {
        int sample(double u, double v) {
            return pixels[Math.clamp((int)(v*height),0,height-1)*width +
                    Math.clamp((int)(u*width),0,width-1)];
        }
    }
    record Mesh(float[] vertices, short[] indices) {
        static Mesh read(ByteBuffer input) {
            int count=input.getInt(), length=input.getInt();
            float[] vertices=new float[count*6];
            short[] indices=new short[length];
            input.asFloatBuffer().get(vertices);
            input.position(input.position()+vertices.length*4);
            input.asShortBuffer().get(indices);
            input.position(input.position()+length*2);
            return new Mesh(vertices,indices);
        }
    }
    record Model(Mesh ink, Mesh face) {}
    static final Mesh FLAT = new Mesh(new float[]{
        -.5f,-.5f,0,0,0,1, .5f,-.5f,0,0,0,1, .5f,.5f,0,0,0,1, -.5f,.5f,0,0,0,1
    }, new short[]{0,1,2,0,2,3});
    static final Map<String,Image> images = new HashMap<>();
    static final Map<String,Model> models = new HashMap<>();
    static final Map<String,Model> simplified = new HashMap<>();

    static void load() {
        for (String name : new String[]{"anger0","anger1","anger2","anger3","drop","surprise",
                "surprisedot","question","gloom","violet","ba","ka","bang","bangdot","heart","spark","shock"}) {
            try {
                models.put(name,loadModel(name));
                simplified.put(name,loadModel(name+"_low"));
                loadImage(name+"_ink");
                loadImage(name+"_face");
            } catch (IOException e) {
                throw new IllegalStateException(name,e);
            }
        }
        try {
            loadImage("ink");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
    private static Model loadModel(String name) throws IOException {
        try (var stream=Art.class.getResourceAsStream("/assets/overreact/models/"+name+".orm")) {
            if (stream==null) throw new IOException("Missing model "+name);
            ByteBuffer input=ByteBuffer.wrap(stream.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
            if (input.getInt()!=0x314d524f) throw new IOException("Invalid mesh "+name);
            return new Model(Mesh.read(input),Mesh.read(input));
        }
    }
    private static void loadImage(String name) throws IOException {
        try (var stream = Art.class.getResourceAsStream("/assets/overreact/textures/reactions/"+name+".png")) {
            if (stream==null) throw new IOException("Missing texture "+name);
            BufferedImage img=ImageIO.read(stream);
            if (img==null) throw new IOException("Invalid texture "+name);
            images.put(name,new Image(img.getWidth(),img.getHeight(),
                    img.getRGB(0,0,img.getWidth(),img.getHeight(),null,0,img.getWidth())));
        }
    }
    static int recolor(int rgb, Settings config, Reaction reaction) {
        double saturation=config.get(SATURATION);
        int color=config.profile(reaction).color;
        if (color==reaction.color && saturation==1) return rgb;
        int r=(rgb>>16)&255, g=(rgb>>8)&255,b=rgb&255;
        int high=Math.max(r,Math.max(g,b)), low=Math.min(r,Math.min(g,b));
        if (high-low<20) return rgb;
        double gray=(r*.3+g*.59+b*.11);
        int result=rgb&0xff000000;
        for (int shift=0;shift<=16;shift+=8) {
            double channel=(rgb>>shift)&255;
            if (color!=reaction.color) {
                double chroma=(high-low)/255.;
                channel=low+chroma*((color>>shift)&255);
            }
            result|=Math.clamp((int)(gray+(channel-gray)*saturation),0,255)<<shift;
        }
        return result;
    }
    interface Drawer {
        void layer(Motion.Part part, Mesh mesh, String texture, double size, double thickness, int color);
    }
    static void draw(Settings config, Reaction reaction, Motion.Part part, Drawer drawer) {
        boolean volume=config.on(MODE);
        Model model=(config.on(DETAIL)?models:simplified).get(part.name());
        double depth=volume ? config.get(THICKNESS) : 0;
        int opacity=(int)(part.alpha()*255)<<24;
        if (config.on(OUTLINE)) {
            double border=1+(config.get(BORDER)-1)*.075;
            drawer.layer(part,volume?model.ink:FLAT,volume?"ink":part.name()+"_ink",border,depth,opacity|0xffffff);
        }
        drawer.layer(part,volume?model.face:FLAT,part.name()+"_face",1,depth,opacity|0xffffff);
    }
}

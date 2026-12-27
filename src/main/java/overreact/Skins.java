package overreact;

import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Skins {
    public static void capture(Identifier id, com.mojang.blaze3d.platform.NativeImage image) {
        put(id,new Art.Image(image.getWidth(),image.getHeight(),image.getPixels()));
    }
    private static final Map<Identifier,Art.Image> CACHE = new LinkedHashMap<>();
    static synchronized void put(Identifier id, Art.Image image) {
        CACHE.put(id,image);
        if (CACHE.size()>64) CACHE.remove(CACHE.keySet().iterator().next());
    }
    private static Map<Identifier,Art.Image> defaults=Map.of();
    static Map<Identifier,Art.Image> loadDefaults(ResourceManager manager) {
        Map<Identifier,Art.Image> result=new LinkedHashMap<>();
        for (var id:manager.listResources("textures/entity/player",key->key.getPath().endsWith(".png")).keySet()) {
            try (var contents=TextureContents.load(manager,id)) {
                var image=contents.image();
                result.put(id,new Art.Image(image.getWidth(),image.getHeight(),image.getPixels()));
            } catch (IOException ex) {
                org.slf4j.LoggerFactory.getLogger("Overreact").warn("Cannot read skin {}",id,ex);
            }
        }
        return result;
    }
    static synchronized void defaults(Map<Identifier,Art.Image> images) { defaults=images; }
    static synchronized Art.Image lookup(Identifier id) {
        return CACHE.getOrDefault(id,defaults.get(id));
    }

    // Calculated from the unfolded skin, with outward winding and top-left UV origin.
    interface Face {
        void quad(float[] corners, int u, int v, int width, int height, boolean flip);
    }
    static void cube(Face target, float x, float y, float z, int w, int h, int d, float grow, int u, int v) {
        float a=x-w/32f-grow, b=x+w/32f+grow, c=y-h/32f-grow, e=y+h/32f+grow;
        float f=z-d/32f-grow, g=z+d/32f+grow;
        target.quad(new float[]{a,e,g, a,c,g, b,c,g, b,e,g},u+d,v+d,w,h,false);
        target.quad(new float[]{b,e,f, b,c,f, a,c,f, a,e,f},u+2*d+w,v+d,w,h,false);
        target.quad(new float[]{a,e,f, a,c,f, a,c,g, a,e,g},u,v+d,d,h,false);
        target.quad(new float[]{b,e,g, b,c,g, b,c,f, b,e,f},u+d+w,v+d,d,h,false);
        target.quad(new float[]{a,e,f, a,e,g, b,e,g, b,e,f},u+d,v,w,d,false);
        target.quad(new float[]{a,c,g, a,c,f, b,c,f, b,c,g},u+d+w,v,w,d,true);
    }
    static double shade(double height, double strength) {
        double f=Math.clamp((height+.22)/.46,0,1);
        return strength*f*f*(3-2*f);
    }
}

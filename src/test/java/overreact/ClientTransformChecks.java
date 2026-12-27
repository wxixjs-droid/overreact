package overreact;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.launch.knot.Knot;

/** Loads transformed classes without launching Minecraft or creating a window. */
public final class ClientTransformChecks {
    public static void main(String[] args) throws Exception {
        var loader=new Knot(EnvType.CLIENT).init(new String[0]);
        for (String name : new String[]{"net.minecraft.client.renderer.entity.LivingEntityRenderer",
                "net.minecraft.client.renderer.texture.SkinTextureDownloader",
                "net.minecraft.client.sounds.SoundManager$Preparations"}) {
            var target=Class.forName(name,false,loader);
            boolean transformed=java.util.Arrays.stream(target.getDeclaredMethods())
                    .anyMatch(m->m.getName().contains("overreact$"));
            if (!transformed) throw new AssertionError(name);
            System.out.println("Transformed "+name);
        }
        Class.forName("overreact.VoiceChecks",true,loader).getMethod("run").invoke(null);
    }
}

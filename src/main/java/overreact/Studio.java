package overreact;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import java.nio.ByteBuffer;
import java.util.function.Supplier;

final class Studio implements AutoCloseable {
    private final Minecraft client=Minecraft.getInstance();
    private final Supplier<PlayerSkin> lookup=client.getSkinManager().createLookup(client.getGameProfile(),false);
    private Scene scene;
    private ByteBuffer buffer;
    private GpuTexture texture;
    private GpuTextureView view;
    double rotation=.32,zoom=1;

    void render(GuiGraphicsExtractor graphics,int x,int y,int width,int height,Motion motion,long now,Settings settings) {
        int factor=Math.max(1,Math.min(3,640/Math.max(width,height)));
        int w=width*factor,h=height*factor;
        var device=RenderSystem.getDevice();
        if (scene==null || w!=scene.width || h!=scene.height) {
            close();
            scene=new Scene(w,h);
            buffer=ByteBuffer.allocateDirect(w*h*4);
            texture=device.createTexture("Overreact Studio",GpuTexture.USAGE_COPY_DST|GpuTexture.USAGE_TEXTURE_BINDING,
                    GpuFormat.RGBA8_UNORM,w,h,1,1);
            view=device.createTextureView(texture);
        }
        PlayerSkin skin=client.player==null ? lookup.get() : client.player.getSkin();
        var image=Skins.lookup(skin.body().texturePath());
        if (image==null) {
            skin=net.minecraft.client.resources.DefaultPlayerSkin.getDefaultSkin();
            image=Skins.lookup(skin.body().texturePath());
        }
        scene.render(motion,now,settings,image,skin.model()==PlayerModelType.SLIM,rotation,zoom);
        buffer.clear();
        for (int color:scene.pixels) {
            buffer.put((byte)(color>>16)).put((byte)(color>>8)).put((byte)color).put((byte)(color>>>24));
        }
        buffer.flip();
        device.createCommandEncoder().writeToTexture(texture,buffer,0,0,0,0,w,h);
        graphics.blit(view,RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST),x,y,x+width,y+height,0,1,0,1);
    }
    public void close() {
        if (view!=null) view.close();
        if (texture!=null) texture.close();
        scene=null;
        view=null;
        texture=null;
    }
}

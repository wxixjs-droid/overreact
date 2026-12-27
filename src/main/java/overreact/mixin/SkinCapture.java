package overreact.mixin;

import overreact.Skins;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SkinTextureDownloader;
import net.minecraft.core.ClientAsset;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

@Mixin(SkinTextureDownloader.class)
abstract class SkinCapture {

    @Inject(method="registerTextureInManager",at=@At("HEAD"))
    private void overreact$copy(ClientAsset.Texture asset, NativeImage image,
                               CallbackInfoReturnable<CompletableFuture<ClientAsset.Texture>> callback) {
        Skins.capture(asset.texturePath(),image);
    }
}

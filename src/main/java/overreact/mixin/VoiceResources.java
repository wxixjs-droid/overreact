package overreact.mixin;

import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import overreact.VoiceBank;

@Mixin(targets="net.minecraft.client.sounds.SoundManager$Preparations")
abstract class VoiceResources {
    @Shadow private Map<Identifier,Resource> soundCache;

    @Inject(method="listResources",at=@At("TAIL"))
    private void overreact$voices(ResourceManager manager,CallbackInfo ci) {
        soundCache=VoiceBank.mount(manager,soundCache);
    }
}

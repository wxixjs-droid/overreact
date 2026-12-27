package overreact.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import overreact.Core;

@Mixin(FishingHook.class)
abstract class Fishing {
    @Shadow private int nibble;
    @Inject(method="catchingFish",at=@At(value="FIELD",target="Lnet/minecraft/world/entity/projectile/FishingHook;nibble:I",
            opcode=181,ordinal=0,shift=At.Shift.AFTER))
    private void overreact$missed(CallbackInfo ci) {
        if (nibble==0 && ((FishingHook)(Object)this).getPlayerOwner() instanceof ServerPlayer player)
            Core.gloom(player,0);
    }
}

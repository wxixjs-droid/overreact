package overreact.mixin;

import com.mojang.datafixers.util.Either;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import overreact.Core;

@Mixin(Player.class)
abstract class PlayerEvents {
    @Inject(method="attack",at=@At("HEAD"))
    private void overreact$attack(Entity target,CallbackInfo ci) {
        if ((Object)this instanceof ServerPlayer player) Core.attacked(player);
    }
}

@Mixin(net.minecraft.world.entity.TamableAnimal.class)
abstract class TameEvents {
    @Inject(method="tame",at=@At("TAIL"))
    private void overreact$tamed(Player owner,CallbackInfo ci) {
        if (owner instanceof ServerPlayer player) Core.tamed(player);
    }
}

@Mixin(ServerPlayer.class)
abstract class SleepEvents {
    @Inject(method="startSleepInBed",at=@At("RETURN"))
    private void overreact$bed(CallbackInfoReturnable<Either<Player.BedSleepingProblem,Unit>> result) {
        if (result.getReturnValue().left().orElse(null)==Player.BedSleepingProblem.NOT_SAFE)
            Core.gloom((ServerPlayer)(Object)this,0);
    }
}

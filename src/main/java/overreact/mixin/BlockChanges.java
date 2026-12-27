package overreact.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import overreact.History;

@Mixin(ServerLevel.class)
abstract class BlockChanges {
    @Inject(method="updatePOIOnBlockStateChange",at=@At("HEAD"))
    private void overreact$changed(BlockPos pos,BlockState old,BlockState current,CallbackInfo ci) {
        if (old.getBlock()!=current.getBlock()) History.removed((ServerLevel)(Object)this,pos);
    }
}

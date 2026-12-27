package overreact.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import overreact.Core;
import overreact.History;

@Mixin(BlockItem.class)
abstract class Placement {
    @Inject(method="place",at=@At("RETURN"))
    private void overreact$placed(BlockPlaceContext context,CallbackInfoReturnable<InteractionResult> result) {
        if (!(context.getPlayer() instanceof ServerPlayer player) || player.isSpectator()) return;
        var pos=context.getClickedPos();
        if (result.getReturnValue().consumesAction()) {
            if (player.level().getBlockState(pos).getBlock()==((BlockItem)(Object)this).getBlock())
                History.placed(player,pos);
        } else if (result.getReturnValue()==InteractionResult.FAIL && !context.getItemInHand().isEmpty() &&
                player.isWithinBlockInteractionRange(pos,1)) Core.failedPlacement(player);
    }
}

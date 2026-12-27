package overreact.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.Merchant;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import overreact.Core;

@Mixin(MerchantMenu.class)
abstract class Trade {
    @Shadow @Final private Merchant trader;
    @Inject(method="setSelectionHint",at=@At("TAIL"))
    private void overreact$stock(int index,CallbackInfo ci) {
        if (!(trader.getTradingPlayer() instanceof ServerPlayer player) || player.containerMenu!=(Object)this) return;
        var offers=trader.getOffers();
        if (index>=0 && index<offers.size() && offers.get(index).isOutOfStock()) Core.gloom(player,0);
    }
}

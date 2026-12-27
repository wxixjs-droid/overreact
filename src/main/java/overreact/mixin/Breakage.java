package overreact.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import overreact.Core;

@Mixin(LivingEntity.class)
abstract class Breakage {
    @Inject(method="onEquippedItemBroken",at=@At("HEAD"))
    private void overreact$broken(ItemStack stack,EquipmentSlot slot,CallbackInfo ci) {
        if ((Object)this instanceof ServerPlayer player && stack.isBroken() &&
                (slot.isArmor() || slot==EquipmentSlot.MAINHAND || slot==EquipmentSlot.OFFHAND))
            Core.gloom(player,1);
    }
}

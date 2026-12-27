package overreact.mixin;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import overreact.Core;

@Mixin(ItemEntity.class)
abstract class LostItem {
    @Unique private static final TagKey<Item> overreact$valuable=TagKey.create(Registries.ITEM,
            Identifier.fromNamespaceAndPath("overreact","valuable"));
    @Inject(method="hurtServer",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/ItemStack;onDestroyed(Lnet/minecraft/world/entity/item/ItemEntity;)V"))
    private void overreact$burned(ServerLevel level,DamageSource source,float damage,CallbackInfoReturnable<Boolean> ci) {
        ItemEntity item=(ItemEntity)(Object)this;
        if (source.is(DamageTypeTags.IS_FIRE) && item.getOwner() instanceof ServerPlayer player &&
                item.getItem().typeHolder().is(overreact$valuable)) Core.gloom(player,2);
    }
}

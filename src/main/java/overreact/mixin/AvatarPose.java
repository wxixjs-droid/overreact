package overreact.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import overreact.WorldEffects;

@Mixin(LivingEntityRenderer.class)
abstract class AvatarPose {
    @Shadow protected EntityModel<?> model;
    @Inject(method="submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
    private void overreact$head(LivingEntityRenderState state,PoseStack pose,SubmitNodeCollector collector,
                               CameraRenderState camera,CallbackInfo ci) {
        if (state instanceof AvatarRenderState avatar && model instanceof PlayerModel player &&
                player.head.visible && WorldEffects.hasEffect(avatar.id)) {
            pose.pushPose();
            player.head.translateAndRotate(pose);
            pose.translate(0,-.25,0);
            pose.scale(-1,-1,1);
            WorldEffects.headPose(avatar.id,pose.last().pose());
            pose.popPose();
        }
    }
}

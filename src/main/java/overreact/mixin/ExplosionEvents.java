package overreact.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import overreact.History;

@Mixin(ServerExplosion.class)
abstract class ExplosionEvents {
    @Shadow @Final private ServerLevel level;
    @WrapMethod(method="interactWithBlocks")
    private void overreact$explosion(List<BlockPos> positions,Operation<Void> original) {
        Runnable check=History.explosion(level,positions);
        original.call(positions);
        check.run();
    }
}

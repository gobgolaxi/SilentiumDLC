package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.module.impl.render.FullbrightModule;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import net.minecraft.world.LightType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Near Fullbright: boost BLOCK light samples on the interface default method.
 * WorldRenderer.getLightmapCoordinates reads light via this path during meshing.
 */
@Mixin(BlockRenderView.class)
public interface BlockRenderViewMixin {
    @Inject(
        method = "getLightLevel(Lnet/minecraft/world/LightType;Lnet/minecraft/util/math/BlockPos;)I",
        at = @At("RETURN"),
        cancellable = true
    )
    private void Silentium$nearFullbrightBlockLight(LightType type, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (type != LightType.BLOCK || pos == null) {
            return;
        }
        if (!FullbrightModule.isNearModeActive()) {
            return;
        }

        int dynamic = FullbrightModule.getDynamicBlockLight(pos);
        if (dynamic <= 0) {
            return;
        }

        Integer base = cir.getReturnValue();
        int current = base == null ? 0 : base;
        if (dynamic > current) {
            cir.setReturnValue(dynamic);
        }
    }
}

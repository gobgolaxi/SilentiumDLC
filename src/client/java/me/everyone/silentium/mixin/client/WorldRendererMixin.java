package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.render.CustomSkyModule;
import me.everyone.silentium.client.module.impl.render.FullbrightModule;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Near Fullbright: boosts block-light in packed lightmap coordinates.
 * Terrain bakes these at section rebuild time — FullbrightModule schedules
 * rebuilds around the player so the glow follows movement.
 * Entities call this every frame, so they light up immediately.
 */
@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {

    // ── Custom sky: cancel vanilla sky + clouds while the module is on ──
    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true)
    private void Silentium$cancelSky(CallbackInfo ci) {
        CustomSkyModule sky = SilentiumCore.getInstance().getModuleManager()
            .getByClass(CustomSkyModule.class).orElse(null);
        if (sky != null && sky.shouldCancelSky()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
    private void Silentium$cancelClouds(CallbackInfo ci) {
        CustomSkyModule sky = SilentiumCore.getInstance().getModuleManager()
            .getByClass(CustomSkyModule.class).orElse(null);
        if (sky != null && sky.shouldCancelClouds()) {
            ci.cancel();
        }
    }

    @Inject(
        method = "getLightmapCoordinates(Lnet/minecraft/world/BlockRenderView;Lnet/minecraft/util/math/BlockPos;)I",
        at = @At("RETURN"),
        cancellable = true
    )
    private static void Silentium$nearFullbrightCoords(
        BlockRenderView world,
        BlockPos pos,
        CallbackInfoReturnable<Integer> cir
    ) {
        Silentium$applyNearLight(pos, cir);
    }

    @Inject(
        method = "getLightmapCoordinates(Lnet/minecraft/world/BlockRenderView;Lnet/minecraft/block/BlockState;Lnet/minecraft/util/math/BlockPos;)I",
        at = @At("RETURN"),
        cancellable = true
    )
    private static void Silentium$nearFullbrightCoordsState(
        BlockRenderView world,
        BlockState state,
        BlockPos pos,
        CallbackInfoReturnable<Integer> cir
    ) {
        Silentium$applyNearLight(pos, cir);
    }

    @Unique
    private static void Silentium$applyNearLight(BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (!FullbrightModule.isNearModeActive() || pos == null) {
            return;
        }

        int dynamic = FullbrightModule.getDynamicBlockLight(pos);
        if (dynamic <= 0) {
            return;
        }

        Integer packedObj = cir.getReturnValue();
        int packed = packedObj == null ? 0 : packedObj;
        // 1.21.4 pack/get* return light levels 0–15.
        int block = LightmapTextureManager.getBlockLightCoordinates(packed);
        if (dynamic <= block) {
            return;
        }

        int sky = LightmapTextureManager.getSkyLightCoordinates(packed);
        cir.setReturnValue(LightmapTextureManager.pack(dynamic, sky));
    }
}

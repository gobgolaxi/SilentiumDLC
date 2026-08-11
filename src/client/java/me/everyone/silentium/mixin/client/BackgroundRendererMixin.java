package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.module.impl.render.AmbienceModule;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Fog;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BackgroundRenderer.class)
public abstract class BackgroundRendererMixin {
    @Inject(method = "applyFog", at = @At("RETURN"), cancellable = true)
    private static void Silentium$applyCustomFog(Camera camera, BackgroundRenderer.FogType fogType, Vector4f fogColor, float viewDistance, boolean thickenFog, float tickDelta, CallbackInfoReturnable<Fog> cir) {
        Fog customFog = AmbienceModule.getCustomFog(cir.getReturnValue());
        if (customFog != null) {
            cir.setReturnValue(customFog);
        }
    }
}

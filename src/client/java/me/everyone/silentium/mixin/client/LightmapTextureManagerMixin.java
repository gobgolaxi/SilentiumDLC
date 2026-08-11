package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.module.impl.render.AmbienceModule;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.Uniform;
import net.minecraft.client.render.LightmapTextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Feeds Ambience world saturation into the lightmap core shader.
 *
 * <p>Vanilla has no saturation uniform; the mod ships a lightmap.fsh override
 * with {@code SaturationFactor}. We set it when BrightnessFactor is bound so
 * the value is always current before the lightmap blit runs.</p>
 */
@Mixin(LightmapTextureManager.class)
public abstract class LightmapTextureManagerMixin {
    @Redirect(
        method = "update",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gl/ShaderProgram;getUniformOrDefault(Ljava/lang/String;)Lnet/minecraft/client/gl/Uniform;"
        )
    )
    private Uniform silentium$applySaturation(ShaderProgram program, String name) {
        if ("BrightnessFactor".equals(name)) {
            program.getUniformOrDefault("SaturationFactor")
                .set(AmbienceModule.getWorldSaturationFactor());
        }
        return program.getUniformOrDefault(name);
    }
}

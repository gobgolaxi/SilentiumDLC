package me.everyone.silentium.client.module.impl.render;

import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;

@ModuleAdd(
    name = "AspectRatio",
    description = "Stretches the world render by using a custom projection aspect ratio",
    category = Category.VISUALS
)
public final class AspectRatioModule extends Module {
    private final NumberSetting aspectRatio = addSetting(new NumberSetting(
        "AspectRatio", "Target 3D aspect ratio used to stretch the world render",
        1.33D, 0.5D, 3.0D, 0.01D));


    public float projectionScale(float windowAspect) {
        float targetAspect = aspectRatio.getValue().floatValue();
        if (targetAspect <= 0.01F || windowAspect <= 0.01F) {
            return 1.0F;
        }
        return windowAspect / targetAspect;
    }
}

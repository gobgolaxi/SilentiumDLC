package me.everyone.silentium.client.module.impl.render;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.minecraft.util.math.ColorHelper;
import net.minecraft.util.math.MathHelper;

@ModuleAdd(
    name = "HitColor",
    description = "Tints hurt entities with the theme accent color",
    category = Category.VISUALS
)
public final class HitColorModule extends Module {
    private static HitColorModule instance;

    private final NumberSetting intensity = addSetting(new NumberSetting(
        "Intensity", "Theme tint strength on hit", 0.75D, 0.1D, 1.0D, 0.05D
    ));

    public HitColorModule() {
        instance = this;
    }

    public static boolean isActive() {
        return instance != null && instance.isEnabled();
    }

    public static int getMixColor() {
        if (instance == null) return 0xFFFFFFFF;
        int accent = ColorHelper.fullAlpha(SilentiumCore.getInstance().getThemeManager().getCurrentTheme().accent());
        float t = MathHelper.clamp(instance.intensity.getValue().floatValue(), 0.1F, 1.0F);
        return ColorHelper.lerp(t, 0xFFFFFFFF, accent);
    }
}

package me.everyone.silentium.client.module.impl.misc;

import java.util.List;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ListSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.minecraft.util.math.MathHelper;

@ModuleAdd(
    name = "Optimization",
    description = "Mild render quality tradeoffs for higher FPS",
    category = Category.MISC
)
public final class OptimizationModule extends Module {
    private final NumberSetting quality = addSetting(new NumberSetting(
        "Quality",
        "Overall visual quality when optimisations are active (1 = mild, lower = faster)",
        0.78D, 0.45D, 1.0D, 0.05D
    ));
    private final ListSetting features = addSetting(new ListSetting(
        "Features",
        "Which render optimisations to apply",
        List.of("FastBlur", "SimpleGlass", "LimitParticles", "FastEsp", "FastPredictions", "FastBlockEsp"),
        List.of("FastBlur", "SimpleGlass", "LimitParticles", "FastEsp", "FastPredictions", "FastBlockEsp")
    ));

    public static OptimizationModule get() {
        return SilentiumCore.getInstance().getModuleManager()
            .getByClass(OptimizationModule.class)
            .orElse(null);
    }

    public static boolean active() {
        OptimizationModule module = get();
        return module != null && module.isEnabled();
    }

    public static float quality() {
        OptimizationModule module = get();
        if (module == null || !module.isEnabled()) {
            return 1.0F;
        }
        return MathHelper.clamp(module.quality.getValue().floatValue(), 0.45F, 1.0F);
    }

    public static boolean feature(String name) {
        OptimizationModule module = get();
        return module != null && module.isEnabled() && module.features.isSelected(name);
    }

    public static float blurQuality() {
        if (!feature("FastBlur")) {
            return 1.0F;
        }
        return MathHelper.clamp(0.35F + quality() * 0.65F, 0.35F, 1.0F);
    }

    public static float blurRadiusScale() {
        if (!feature("FastBlur")) {
            return 1.0F;
        }
        return MathHelper.clamp(0.60F + quality() * 0.40F, 0.60F, 1.0F);
    }

    public static boolean simpleGlass() {
        return feature("SimpleGlass");
    }

    public static int particleCap(int fallback) {
        if (!feature("LimitParticles")) {
            return fallback;
        }
        return Math.max(16, Math.round(40.0F + quality() * 90.0F));
    }

    public static int particleSpawnScale(int base) {
        if (!feature("LimitParticles")) {
            return base;
        }
        return Math.max(1, Math.round(base * (0.55F + quality() * 0.45F)));
    }

    public static boolean particleGlowAllowed() {
        if (!feature("LimitParticles")) {
            return true;
        }
        return quality() >= 0.75F;
    }

    public static float particleViewDistance() {
        if (!feature("LimitParticles")) {
            return 96.0F;
        }
        return 42.0F + quality() * 54.0F;
    }

    public static int espAngularStep(int fullStep) {
        if (!feature("FastEsp")) {
            return fullStep;
        }
        return Math.max(fullStep, Math.round(2.0F + (1.0F - quality()) * 6.0F));
    }

    public static int maxArrows(int full) {
        if (!feature("FastEsp")) {
            return full;
        }
        return Math.max(6, Math.round(full * (0.55F + quality() * 0.45F)));
    }

    public static int predictionPoints(int maxPoints) {
        if (!feature("FastPredictions")) {
            return maxPoints;
        }
        return Math.max(18, Math.round(maxPoints * (0.48F + quality() * 0.52F)));
    }

    public static int blockEspRescanTicks() {
        if (!feature("FastBlockEsp")) {
            return 1;
        }
        return Math.max(1, Math.round(1.0F + (1.0F - quality()) * 7.0F));
    }
}

package me.everyone.silentium.client.module.impl.movement;

import java.util.List;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
/**
 * Port of Nuclear ElytraBooster — multiplies firework elytra boost (vanilla 1.5)
 * with optional pitch-angle tables. Applied from {@code FireworkRocketEntityMixin}.
 */
@ModuleAdd(
    name = "ElytraBooster",
    description = "Boosts elytra flight speed from fireworks",
    category = Category.MOVEMENT
)
public final class ElytraBoosterModule extends Module {
    private static final double VANILLA_BOOST = 1.5D;
    private static final double BOOST_SCALE = 0.1D;
    private static final double BOOST_LERP = 0.5D;

    private final ModeSetting mode = addSetting(new ModeSetting(
        "Mode",
        "Boost preset",
        "Custom",
        List.of("Custom", "Bravo", "ReallyWorld")
    ));
    private final BooleanSetting speedByAngle = addSetting(new BooleanSetting(
        "SpeedByAngle",
        "Use different speeds depending on pitch angle",
        false,
        this::isCustom
    ));

    private final NumberSetting speedXZ = addSetting(new NumberSetting(
        "SpeedXZ", "Horizontal firework boost multiplier", 1.65D, 1.5D, 2.5D, 0.01D,
        () -> isCustom() && !speedByAngle.getValue()
    ));
    private final NumberSetting speedY = addSetting(new NumberSetting(
        "SpeedY", "Vertical firework boost multiplier", 1.59D, 1.5D, 2.5D, 0.01D,
        () -> isCustom() && !speedByAngle.getValue()
    ));

    // XZ by pitch (Custom + SpeedByAngle)
    private final NumberSetting xz0_5 = angleSlider("XZ0-5", 1.60D, true);
    private final NumberSetting xz5_10 = angleSlider("XZ5-10", 1.62D, true);
    private final NumberSetting xz10_15 = angleSlider("XZ10-15", 1.65D, true);
    private final NumberSetting xz15_20 = angleSlider("XZ15-20", 1.68D, true);
    private final NumberSetting xz20_25 = angleSlider("XZ20-25", 1.74D, true);
    private final NumberSetting xz25_30 = angleSlider("XZ25-30", 1.80D, true);
    private final NumberSetting xz30_35 = angleSlider("XZ30-35", 1.80D, true);
    private final NumberSetting xz35_40 = angleSlider("XZ35-40", 1.80D, true);

    // Y by pitch
    private final NumberSetting y0_5 = angleSlider("Y0-5", 1.59D, false);
    private final NumberSetting y5_10 = angleSlider("Y5-10", 1.60D, false);
    private final NumberSetting y10_15 = angleSlider("Y10-15", 1.61D, false);
    private final NumberSetting y15_20 = angleSlider("Y15-20", 1.62D, false);
    private final NumberSetting y20_25 = angleSlider("Y20-25", 1.68D, false);
    private final NumberSetting y25_30 = angleSlider("Y25-30", 1.74D, false);
    private final NumberSetting y30_35 = angleSlider("Y30-35", 1.95D, false);
    private final NumberSetting y35_40 = angleSlider("Y35-40", 2.00D, false);


    private NumberSetting angleSlider(String name, double def, boolean xz) {
        String axis = xz ? "XZ" : "Y";
        return addSetting(new NumberSetting(
            name,
            axis + " boost for this pitch band",
            def,
            1.5D,
            2.5D,
            0.01D,
            this::isCustomAngle
        ));
    }

    private boolean isCustom() {
        return "Custom".equals(mode.getValue());
    }

    private boolean isCustomAngle() {
        return isCustom() && speedByAngle.getValue();
    }

    public static ElytraBoosterModule get() {
        return SilentiumCore.getInstance().getModuleManager()
            .getByClass(ElytraBoosterModule.class)
            .orElse(null);
    }

    public static boolean isActive() {
        ElytraBoosterModule module = get();
        return module != null && module.isEnabled();
    }

    /**
     * Vanilla firework boost formula with configurable XZ / Y multipliers instead of 1.5.
     */
    public static Vec3d applyBoost(Vec3d rotation, Vec3d velocity, float pitchDegrees) {
        ElytraBoosterModule module = get();
        double speedXZ = VANILLA_BOOST;
        double speedY = VANILLA_BOOST;
        if (module != null && module.isEnabled()) {
            double[] speeds = module.resolveSpeeds(pitchDegrees);
            speedXZ = speeds[0];
            speedY = speeds[1];
        }

        return velocity.add(
            rotation.x * BOOST_SCALE + (rotation.x * speedXZ - velocity.x) * BOOST_LERP,
            rotation.y * BOOST_SCALE + (rotation.y * speedY - velocity.y) * BOOST_LERP,
            rotation.z * BOOST_SCALE + (rotation.z * speedXZ - velocity.z) * BOOST_LERP
        );
    }

    private double[] resolveSpeeds(float pitchDegrees) {
        float absPitch = Math.abs(pitchDegrees);
        return switch (mode.getValue()) {
            case "Bravo" -> bravoSpeeds(absPitch);
            case "ReallyWorld" -> reallyWorldSpeeds(absPitch);
            default -> customSpeeds(absPitch);
        };
    }

    private double[] customSpeeds(float absPitch) {
        if (!speedByAngle.getValue()) {
            return new double[] { speedXZ.getValue(), speedY.getValue() };
        }
        return new double[] {
            pickBand(absPitch, xz0_5, xz5_10, xz10_15, xz15_20, xz20_25, xz25_30, xz30_35, xz35_40),
            pickBand(absPitch, y0_5, y5_10, y10_15, y15_20, y20_25, y25_30, y30_35, y35_40)
        };
    }

    /** Bravo preset — Nuclear-style angle tables. */
    private static double[] bravoSpeeds(float absPitch) {
        return new double[] {
            pickBand(absPitch, 1.60D, 1.62D, 1.65D, 1.68D, 1.74D, 1.80D, 1.80D, 1.80D),
            pickBand(absPitch, 1.59D, 1.60D, 1.61D, 1.62D, 1.68D, 1.74D, 1.95D, 2.00D)
        };
    }

    /** ReallyWorld — slightly softer to stay under common AC limits. */
    private static double[] reallyWorldSpeeds(float absPitch) {
        return new double[] {
            pickBand(absPitch, 1.55D, 1.56D, 1.58D, 1.60D, 1.63D, 1.66D, 1.70D, 1.72D),
            pickBand(absPitch, 1.52D, 1.53D, 1.54D, 1.56D, 1.60D, 1.64D, 1.72D, 1.78D)
        };
    }

    private static double pickBand(float absPitch, NumberSetting... bands) {
        double[] values = new double[bands.length];
        for (int i = 0; i < bands.length; i++) {
            values[i] = bands[i].getValue();
        }
        return pickBand(absPitch, values);
    }

    private static double pickBand(float absPitch, double... bands) {
        int index = MathHelper.clamp((int) (absPitch / 5.0F), 0, bands.length - 1);
        return bands[index];
    }
}

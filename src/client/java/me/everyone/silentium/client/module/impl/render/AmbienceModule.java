package me.everyone.silentium.client.module.impl.render;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Fog;
import net.minecraft.client.world.ClientWorld;

@ModuleAdd(
    name = "Ambience",
    description = "Overrides client-side ambience",
    category = Category.VISUALS
)
public final class AmbienceModule extends Module {
    private static long lastServerTimeOfDay;
    private static boolean lastServerTickDayTime = true;
    private static boolean hasServerTime;

    private final BooleanSetting customTime = addSetting(new BooleanSetting(
        "CustomTime",
        "Override the client-side world time",
        true
    ));
    private final NumberSetting timeHour = addSetting(new NumberSetting(
        "Time",
        "Hour to render in the world",
        21.0D,
        0.0D,
        23.0D,
        1.0D,
        customTime::getValue
    ));

    private final BooleanSetting customFog = addSetting(new BooleanSetting(
        "CustomFog",
        "Override fog with custom distance and theme color",
        false
    ));
    private final NumberSetting fogStart = addSetting(new NumberSetting(
        "FogStart",
        "Distance where fog begins",
        0.0D,
        0.0D,
        500.0D,
        0.5D,
        customFog::getValue
    ));
    private final NumberSetting fogEnd = addSetting(new NumberSetting(
        "FogEnd",
        "Distance where fog is fully opaque",
        80.0D,
        1.0D,
        500.0D,
        1.0D,
        customFog::getValue
    ));

    private final BooleanSetting customSaturation = addSetting(new BooleanSetting(
        "CustomSaturation",
        "Override world color saturation through the lightmap",
        false
    ));
    private final NumberSetting saturation = addSetting(new NumberSetting(
        "Saturation",
        "World color saturation (0 = gray, 1 = vanilla, 2 = vivid)",
        1.0D,
        0.0D,
        2.0D,
        0.05D,
        customSaturation::getValue
    ));


    @Override
    protected void onEnable() {
        applyCustomTime(MinecraftClient.getInstance().world, false);
    }

    @Override
    protected void onDisable() {
        ClientWorld world = MinecraftClient.getInstance().world;
        if (world == null || !hasServerTime) {
            return;
        }

        world.setTime(world.getTime(), lastServerTimeOfDay, lastServerTickDayTime);
    }

    public static Fog getCustomFog(Fog original) {
        return SilentiumCore.getInstance()
            .getModuleManager()
            .getByClass(AmbienceModule.class)
            .filter(Module::isEnabled)
            .filter(module -> module.customFog.getValue())
            .map(module -> {
                Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
                int accent = theme.accent();
                float r = ((accent >> 16) & 0xFF) / 255.0F;
                float g = ((accent >> 8) & 0xFF) / 255.0F;
                float b = (accent & 0xFF) / 255.0F;
                return new Fog(
                    module.fogStart.getValue().floatValue(),
                    module.fogEnd.getValue().floatValue(),
                    original.shape(),
                    r, g, b, 1.0F
                );
            })
            .orElse(null);
    }

    public static Long getCustomTimeOfDay(ClientWorld world) {
        return SilentiumCore.getInstance()
            .getModuleManager()
            .getByClass(AmbienceModule.class)
            .filter(Module::isEnabled)
            .filter(module -> module.customTime.getValue())
            .map(module -> module.hourToTimeOfDay(module.timeHour.getValue()))
            .orElse(null);
    }

    /**
     * Lightmap saturation multiplier fed into the core lightmap shader.
     * {@code 1.0} keeps vanilla colors (also used when the feature is off).
     */
    public static float getWorldSaturationFactor() {
        return SilentiumCore.getInstance()
            .getModuleManager()
            .getByClass(AmbienceModule.class)
            .filter(Module::isEnabled)
            .filter(module -> module.customSaturation.getValue())
            .map(module -> module.saturation.getValue().floatValue())
            .orElse(1.0F);
    }

    public static void applyCustomTime(ClientWorld world, boolean tickDayTime) {
        if (world == null) {
            return;
        }

        Long customTimeOfDay = getCustomTimeOfDay(world);
        if (customTimeOfDay == null) {
            return;
        }

        world.setTime(world.getTime(), customTimeOfDay, tickDayTime);
    }

    public static void rememberServerTime(long timeOfDay, boolean tickDayTime) {
        lastServerTimeOfDay = timeOfDay;
        lastServerTickDayTime = tickDayTime;
        hasServerTime = true;
    }

    @EventHandler
    private void onTick(TickEvent event) {
        applyCustomTime(event.getClient().world, false);
    }

    private long hourToTimeOfDay(double hourValue) {
        long hour = Math.round(hourValue) % 24L;
        return (hour * 1000L + 18000L) % 24000L;
    }
}

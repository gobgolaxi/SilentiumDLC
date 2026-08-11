package me.everyone.silentium.client.module.impl.render;

import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;

@ModuleAdd(
    name = "SeeInvisibles",
    description = "Render invisible players with configurable transparency",
    category = Category.VISUALS
)
public final class SeeInvisiblesModule extends Module {
    private static SeeInvisiblesModule instance;

    private final NumberSetting alpha = addSetting(new NumberSetting(
        "Alpha",
        "Opacity of invisible players",
        110.0D,
        10.0D,
        255.0D,
        1.0D
    ));

    public SeeInvisiblesModule() {
        
        instance = this;
    }

    public static boolean isActive() {
        return instance != null && instance.isEnabled();
    }

    public static int getAlpha() {
        return instance == null ? 110 : instance.alpha.getValue().intValue();
    }
}

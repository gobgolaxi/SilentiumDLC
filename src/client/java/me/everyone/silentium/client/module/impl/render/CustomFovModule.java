package me.everyone.silentium.client.module.impl.render;

import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;

@ModuleAdd(
    name = "CustomFOV",
    description = "Overrides the in-game field of view with a static value",
    category = Category.VISUALS
)
public final class CustomFovModule extends Module {
    private final NumberSetting fov = addSetting(new NumberSetting("Fov", "Static field of view to use while enabled", 110.0D, 30.0D, 170.0D, 1.0D));


    public float getFov() {
        return fov.getValue().floatValue();
    }
}

package me.everyone.silentium.client.module.impl.render;

import java.util.List;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;

@ModuleAdd(
    name = "TargetESP",
    description = "Renders a visual effect on the current target",
    category = Category.VISUALS
)
public final class TargetEspModule extends Module {
    private final ModeSetting style = addSetting(new ModeSetting(
        "Style",
        "Target ESP style",
        "Marker",
        List.of("Marker", "Crystals", "Dushi")
    ));
    private final NumberSetting dushiSpeed = addSetting(new NumberSetting(
        "DushiSpeed",
        "Orbit speed of soul sprites",
        1.0D,
        0.25D,
        3.0D,
        0.05D,
        () -> "Dushi".equalsIgnoreCase(style.getValue()) || "Души".equalsIgnoreCase(style.getValue())
    ));


    public String getStyle() {
        return style.getValue();
    }

    public float getDushiSpeed() {
        return dushiSpeed.getValue().floatValue();
    }
}

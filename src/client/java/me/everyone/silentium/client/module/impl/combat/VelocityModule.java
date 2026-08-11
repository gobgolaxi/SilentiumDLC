package me.everyone.silentium.client.module.impl.combat;

import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;

@ModuleAdd(
    name = "Velocity",
    description = "Reduces or cancels knockback",
    category = Category.COMBAT
)
public final class VelocityModule extends Module {
    private final NumberSetting horizontal = addSetting(new NumberSetting("Horizontal", "Horizontal knockback percent", 0.0D, 0.0D, 100.0D, 1.0D));
    private final NumberSetting vertical = addSetting(new NumberSetting("Vertical", "Vertical knockback percent", 0.0D, 0.0D, 100.0D, 1.0D));


    public double getHorizontalMultiplier() {
        return horizontal.getValue() / 100.0D;
    }

    public double getVerticalMultiplier() {
        return vertical.getValue() / 100.0D;
    }
}

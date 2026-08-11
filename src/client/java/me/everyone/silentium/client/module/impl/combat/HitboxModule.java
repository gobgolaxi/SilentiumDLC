package me.everyone.silentium.client.module.impl.combat;

import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;

@ModuleAdd(
    name = "Hitbox",
    description = "Expands other players' hitboxes",
    category = Category.COMBAT
)
public final class HitboxModule extends Module {
    private final NumberSetting size =
        addSetting(new NumberSetting("Size", "Hitbox expansion in blocks", 0.3, 0.0, 1.0, 0.05));


    public double getExpand() {
        return size.getValue();
    }
}

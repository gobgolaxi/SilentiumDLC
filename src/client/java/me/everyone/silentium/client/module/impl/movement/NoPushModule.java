package me.everyone.silentium.client.module.impl.movement;

import java.util.List;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ListSetting;

@ModuleAdd(
    name = "NoPush",
    description = "Prevents push from entities, blocks and water",
    category = Category.MOVEMENT
)
public final class NoPushModule extends Module {
    private final ListSetting modes = addSetting(new ListSetting(
        "Modes",
        "Which push sources should be ignored",
        List.of("Entities", "Blocks", "Water"),
        List.of("Entities", "Blocks", "Water")
    ));


    public boolean entities() {
        return modes.isSelected("Entities");
    }

    public boolean blocks() {
        return modes.isSelected("Blocks");
    }

    public boolean water() {
        return modes.isSelected("Water");
    }
}

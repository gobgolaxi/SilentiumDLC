package me.everyone.silentium.client.module.impl.render;

import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ListSetting;
import java.util.List;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;

@ModuleAdd(
    name = "Animations",
    description = "Animate vanilla Minecraft screens",
    category = Category.VISUALS
)
public final class AnimationsModule extends Module {
    private final ListSetting targets = addSetting(new ListSetting(
        "Targets",
        "Vanilla UI parts that should animate",
        List.of("Inventory", "Chat", "Tab"),
        List.of("Inventory", "Chat", "Tab")
    ));


    public boolean shouldAnimate(Screen screen) {
        if (screen == null) {
            return false;
        }

        return shouldAnimateInventory(screen) || shouldAnimateChat(screen);
    }

    public boolean shouldAnimateChat(Screen screen) {
        return targets.isSelected("Chat") && screen instanceof ChatScreen;
    }

    public boolean shouldAnimateInventory(Screen screen) {
        return targets.isSelected("Inventory") && screen instanceof HandledScreen<?>;
    }

    public boolean shouldAnimateChatHud() {
        return targets.isSelected("Chat");
    }

    public boolean shouldAnimateTab() {
        return targets.isSelected("Tab");
    }
}

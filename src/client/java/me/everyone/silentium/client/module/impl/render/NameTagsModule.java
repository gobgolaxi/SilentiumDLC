package me.everyone.silentium.client.module.impl.render;

import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ListSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import java.util.List;

@ModuleAdd(
    name = "NameTags",
    description = "Replaces vanilla player name tags with custom ones",
    category = Category.VISUALS,
    enabled = true
)
public final class NameTagsModule extends Module {
    private static final List<String> OPTIONS = List.of(
            "Armor", "Head", "Health", "FriendTag", "BotTag", "InvisiblePlayers"
    );

    /** Fast flag for mixins — avoids ModuleManager lookup on every entity render. */
    private static volatile boolean active;

    private final ListSetting elements = addSetting(new ListSetting(
            "Elements", "Which parts to display",
            OPTIONS,
            List.of("Armor", "Head", "Health", "FriendTag", "BotTag", "InvisiblePlayers")
    ));

    private final NumberSetting textSize = addSetting(
            new NumberSetting("TextSize", "Nametag font size", 10.0D, 3.0D, 16.0D, 0.5D)
    );


    public static boolean isActive() {
        return active;
    }

    @Override
    protected void onEnable() {
        active = true;
    }

    @Override
    protected void onDisable() {
        active = false;
    }

    public boolean showArmor() {
        return elements.isSelected("Armor");
    }

    public boolean showHead() {
        return elements.isSelected("Head");
    }

    public boolean showHealth() {
        return elements.isSelected("Health");
    }

    public boolean showFriendTag() {
        return elements.isSelected("FriendTag");
    }

    public boolean showBotTag() {
        return elements.isSelected("BotTag");
    }

    public boolean showInvisiblePlayers() {
        return elements.isSelected("InvisiblePlayers");
    }

    public float textSize() {
        return textSize.getValue().floatValue();
    }
}

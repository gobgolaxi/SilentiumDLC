package me.everyone.silentium.client.module.impl.render;

import java.util.List;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ListSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;

@ModuleAdd(
    name = "ItemESP",
    description = "NameTags-style labels for dropped items",
    category = Category.VISUALS
)
public final class ItemEspModule extends Module {
    private static final List<String> OPTIONS = List.of(
        "Count",
        "Durability",
        "Icon"
    );

    private static volatile boolean active;

    private final NumberSetting range = addSetting(new NumberSetting(
        "Range",
        "Maximum distance to show item labels",
        48.0D, 8.0D, 128.0D, 1.0D
    ));
    private final NumberSetting textSize = addSetting(new NumberSetting(
        "TextSize",
        "Label font size",
        9.0D, 5.0D, 16.0D, 0.5D
    ));
    private final ListSetting elements = addSetting(new ListSetting(
        "Elements",
        "What to show on item labels",
        OPTIONS,
        List.of("Count", "Durability", "Icon")
    ));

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

    public float range() {
        return range.getValue().floatValue();
    }

    public float textSize() {
        return textSize.getValue().floatValue();
    }

    public boolean showCount() {
        return elements.isSelected("Count");
    }

    public boolean showDurability() {
        return elements.isSelected("Durability");
    }

    public boolean showIcon() {
        return elements.isSelected("Icon");
    }
}

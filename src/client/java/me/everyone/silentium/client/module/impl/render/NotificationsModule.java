package me.everyone.silentium.client.module.impl.render;

import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;

@ModuleAdd(
    name = "Notifications",
    description = "Shows animated client notifications",
    category = Category.VISUALS,
    enabled = true
)
public final class NotificationsModule extends Module {
    private final BooleanSetting moduleToggles = addSetting(new BooleanSetting("ModuleToggles", "Show module toggle notifications", true));
    private final BooleanSetting renderInWatermark = addSetting(new BooleanSetting("RenderInWatermark", "Render notifications inside the watermark instead of the default list", false));
    private final NumberSetting maxVisible = addSetting(new NumberSetting("MaxVisible", "Maximum visible notifications", 4.0D, 1.0D, 8.0D, 1.0D));
    private final NumberSetting duration = addSetting(new NumberSetting("Duration", "Notification lifetime in seconds", 2.5D, 1.0D, 8.0D, 0.1D));


    public boolean moduleToggles() {
        return moduleToggles.getValue();
    }

    public boolean renderInWatermark() {
        return renderInWatermark.getValue();
    }

    public int getMaxVisible() {
        return maxVisible.getValue().intValue();
    }

    public long getDurationMs() {
        return (long) (duration.getValue() * 1000.0D);
    }
}

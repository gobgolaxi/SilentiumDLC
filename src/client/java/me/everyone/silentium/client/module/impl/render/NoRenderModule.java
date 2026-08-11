package me.everyone.silentium.client.module.impl.render;

import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ListSetting;
import java.util.List;

@ModuleAdd(
    name = "NoRender",
    description = "Hides annoying visual overlays",
    category = Category.VISUALS
)
public final class NoRenderModule extends Module {
    private final ListSetting options = addSetting(new ListSetting("Options", "Render suppressions to enable",
            List.of("Fire", "Water", "InWall", "HurtCam", "Portal", "Nausea", "BobView", "Scoreboard"),
            List.of("Fire", "InWall", "HurtCam", "Portal", "Nausea")));


    public boolean hideFireOverlay()   { return options.isSelected("Fire"); }
    public boolean hideWaterOverlay()  { return options.isSelected("Water"); }
    public boolean hideInWallOverlay() { return options.isSelected("InWall"); }
    public boolean hideHurtCam()       { return options.isSelected("HurtCam"); }
    public boolean hidePortalOverlay() { return options.isSelected("Portal"); }
    public boolean hideNauseaOverlay() { return options.isSelected("Nausea"); }
    public boolean hideBobView()       { return options.isSelected("BobView"); }
    public boolean hideScoreboard()    { return options.isSelected("Scoreboard"); }
}

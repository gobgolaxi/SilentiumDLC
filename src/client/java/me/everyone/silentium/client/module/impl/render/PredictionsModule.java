package me.everyone.silentium.client.module.impl.render;

import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.ListSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import java.util.List;

@ModuleAdd(
    name = "Predictions",
    description = "Shows where projectiles will land",
    category = Category.VISUALS
)
public final class PredictionsModule extends Module {

    private final ListSetting projectiles = addSetting(new ListSetting(
        "Projectiles", "Projectile types to visualise",
        List.of("EnderPearl", "Snowball", "Arrow", "Trident", "Egg", "ExpBottle"),
        List.of("EnderPearl", "Snowball", "Arrow", "Trident")));

    private final BooleanSetting renderThroughWalls = addSetting(new BooleanSetting(
        "ThroughWalls", "Render prediction through blocks", true));

    private final NumberSetting maxPoints = addSetting(new NumberSetting(
        "MaxPoints", "Maximum trajectory simulation points", 120.0, 20.0, 300.0, 1.0));

    private final NumberSetting lineWidth = addSetting(new NumberSetting(
        "LineWidth", "Trajectory line width", 2.0, 1.0, 5.0, 0.1));

    private final NumberSetting markerSize = addSetting(new NumberSetting(
        "MarkerSize", "Landing marker radius (blocks)", 0.35, 0.08, 1.2, 0.01));

    private final NumberSetting alpha = addSetting(new NumberSetting(
        "Alpha", "Overall rendering opacity", 220.0, 40.0, 255.0, 1.0));


    public boolean shows(String type)    { return projectiles.isSelected(type); }
    public boolean renderThroughWalls()  { return renderThroughWalls.getValue(); }
    public int     getMaxPoints()        { return maxPoints.getValue().intValue(); }
    public float   getLineWidth()        { return lineWidth.getValue().floatValue(); }
    public float   getMarkerSize()       { return markerSize.getValue().floatValue(); }
    public int     getAlpha()            { return alpha.getValue().intValue(); }
}

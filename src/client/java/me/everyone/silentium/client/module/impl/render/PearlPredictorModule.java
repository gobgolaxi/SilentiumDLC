package me.everyone.silentium.client.module.impl.render;

import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;

@ModuleAdd(
    name = "PearlPredictor",
    description = "Shows where thrown pearls will land",
    category = Category.VISUALS
)
public final class PearlPredictorModule extends Module {
    private final BooleanSetting renderThroughWalls = addSetting(new BooleanSetting("ThroughWalls", "Render prediction over blocks and entities", true));
    private final BooleanSetting hitMarker = addSetting(new BooleanSetting("HitMarker", "Render impact marker at landing point", true));
    private final NumberSetting maxPoints = addSetting(new NumberSetting("MaxPoints", "Maximum trajectory simulation points", 80.0D, 20.0D, 200.0D, 1.0D));
    private final NumberSetting lineWidth = addSetting(new NumberSetting("LineWidth", "Trajectory line width", 2.0D, 1.0D, 5.0D, 0.1D));
    private final NumberSetting markerSize = addSetting(new NumberSetting("MarkerSize", "Impact marker size", 0.14D, 0.05D, 0.5D, 0.01D, hitMarker::getValue));
    private final NumberSetting alpha = addSetting(new NumberSetting("Alpha", "Trajectory alpha", 220.0D, 40.0D, 255.0D, 1.0D));


    public boolean onlyOwn() {
        return false;
    }

    public boolean renderThroughWalls() {
        return renderThroughWalls.getValue();
    }

    public boolean hitMarker() {
        return hitMarker.getValue();
    }

    public int getMaxPoints() {
        return maxPoints.getValue().intValue();
    }

    public float getLineWidth() {
        return lineWidth.getValue().floatValue();
    }

    public float getMarkerSize() {
        return markerSize.getValue().floatValue();
    }

    public int getAlpha() {
        return alpha.getValue().intValue();
    }
}

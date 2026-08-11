package me.everyone.silentium.client.module.impl.render;

import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.minecraft.util.math.MathHelper;

@ModuleAdd(
    name = "ViewModel",
    description = "Adjust first-person hand position, scale and FOV",
    category = Category.VISUALS
)
public final class CustomHandsModule extends Module {
    private static final float SAFE_POS_X = 0.85F;
    private static final float SAFE_POS_Y = 0.75F;
    private static final float SAFE_POS_Z = 0.65F;
    private static final float SAFE_SCALE_MIN = 0.65F;
    private static final float SAFE_SCALE_MAX = 1.35F;
    private static final float SAFE_HANDS_FOV_MIN = 30.0F;
    private static final float SAFE_HANDS_FOV_MAX = 150.0F;

    private final NumberSetting leftPosX = addSetting(new NumberSetting("LeftPosX", "Left hand horizontal offset", 0.0D, -0.85D, 0.85D, 0.01D));
    private final NumberSetting rightPosX = addSetting(new NumberSetting("RightPosX", "Right hand horizontal offset", 0.0D, -0.85D, 0.85D, 0.01D));
    private final NumberSetting posY = addSetting(new NumberSetting("PosY", "Hand vertical offset", 0.0D, -0.75D, 0.75D, 0.01D));
    private final NumberSetting posZ = addSetting(new NumberSetting("PosZ", "Hand depth offset", 0.0D, -0.65D, 0.65D, 0.01D));
    private final NumberSetting scale = addSetting(new NumberSetting("Scale", "Hand scale", 1.0D, 0.65D, 1.35D, 0.01D));
    private final BooleanSetting handsFov = addSetting(new BooleanSetting(
            "HandsFov",
            "Override first-person hand FOV independently from world FOV",
            false
    ));
    private final NumberSetting handsFovValue = addSetting(new NumberSetting(
            "HandsFovValue",
            "Field of view used only for first-person hands",
            70.0D,
            30.0D,
            150.0D,
            1.0D,
            handsFov::getValue
    ));


    public float leftPosX() {
        return MathHelper.clamp(leftPosX.getValue().floatValue(), -SAFE_POS_X, SAFE_POS_X);
    }

    public float rightPosX() {
        return MathHelper.clamp(rightPosX.getValue().floatValue(), -SAFE_POS_X, SAFE_POS_X);
    }

    public float posY() {
        return MathHelper.clamp(posY.getValue().floatValue(), -SAFE_POS_Y, SAFE_POS_Y);
    }

    public float posZ() {
        return MathHelper.clamp(posZ.getValue().floatValue(), -SAFE_POS_Z, SAFE_POS_Z);
    }

    public float scale() {
        return MathHelper.clamp(scale.getValue().floatValue(), SAFE_SCALE_MIN, SAFE_SCALE_MAX);
    }

    public boolean isHandsFovEnabled() {
        return isEnabled() && handsFov.getValue();
    }

    public float getHandsFov() {
        return MathHelper.clamp(handsFovValue.getValue().floatValue(), SAFE_HANDS_FOV_MIN, SAFE_HANDS_FOV_MAX);
    }
}

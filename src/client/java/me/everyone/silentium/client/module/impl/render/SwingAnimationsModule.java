package me.everyone.silentium.client.module.impl.render;

import java.util.List;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

@ModuleAdd(
    name = "SwingAnimations",
    description = "Custom first-person hand swing animations",
    category = Category.VISUALS
)
public final class SwingAnimationsModule extends Module {
    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Swing animation style", "None",
            List.of("None", "Smooth", "Self", "Self 2", "Down", "Forward", "Touch", "BlockHit", "Pander", "Curt")));
    private final NumberSetting power = addSetting(new NumberSetting("Power", "Swing power", 3.0D, 0.0D, 10.0D, 1.0D,
            () -> {
                String m = mode.getValue();
                return !m.equals("Pander") && !m.equals("BlockHit") && !m.equals("Forward") && !m.equals("Curt") && !m.equals("None");
            }));
    private final NumberSetting angle = addSetting(new NumberSetting("Angle", "Swing angle", 90.0D, 0.0D, 360.0D, 5.0D,
            () -> mode.getValue().equals("Self") || mode.getValue().equals("Self 2")));


    /** Replaces vanilla swingArm for the main hand (called from HeldItemRendererSwingMixin). */
    public void renderSwordAnimation(MatrixStack matrices, float swingProgress, float equipProgress, Arm arm) {
        float power = this.power.getValue().floatValue();
        float angle = this.angle.getValue().floatValue();
        float anim = (float) Math.sin(swingProgress * (Math.PI / 2) * 2);
        float sin2 = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
        switch (mode.getValue()) {
            case "Smooth" -> {
                matrices.translate(0.56F, -0.52F, -0.72F);
                float swingPower = power * 10.0F;
                float f = MathHelper.sin(swingProgress * swingProgress * (float) Math.PI);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(45.0F + f * (-swingPower / 4.0F)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sin2 * -(swingPower / 4.0F)));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -swingPower));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-45.0F));
            }
            case "Self 2" -> {
                matrices.translate(0.56F, -0.52F, -0.72F);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90.0F));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-30.0F));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-angle - (power * 10.0F) * anim));
            }
            case "Self" -> {
                matrices.translate(0.56F, -0.52F, -0.72F);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90.0F));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-60.0F));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-angle - (power * 10.0F) * anim));
            }
            case "Forward" -> {
                matrices.translate(0.56F, -0.52F, -0.72F);
                matrices.translate(0.0F, 0.0F, -0.3F * sin2);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -35.0F));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sin2 * 35.0F));
            }
            case "Down" -> {
                matrices.translate(0.56F, -0.52F - (anim * power / 24.0F), -0.72F);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90.0F));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-30.0F));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90.0F));
            }
            case "Touch" -> {
                matrices.translate(0.56F, -0.52F, -0.72F);
                matrices.scale(1.0F, 1.0F, 1.0F + anim * power / 4.0F);
                matrices.translate(0.0F, 0.0F, -0.265F);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-100.0F));
            }
            case "Curt" -> {
                matrices.translate(0.56F, -0.52F, -0.72F);
                float sqrtSwing = MathHelper.sqrt(swingProgress);
                float sinMain = MathHelper.sin(sqrtSwing * (float) Math.PI);
                float sinExtra = MathHelper.sin(swingProgress * (float) Math.PI);
                matrices.translate(0.4F - sinMain * 0.2F, -0.2F + sinMain * 0.3F, -0.5F - sinExtra * 0.2F);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(91.0F));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-40.0F + sinMain * -100.0F));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-60.0F));
            }
            case "Pander" -> {
                matrices.translate(0.56F, -0.52F, -0.72F);
                matrices.scale(0.8F, 0.8F, 0.8F);
                float anim2 = equipProgress;
                matrices.translate(0.3F - anim * 0.15F, 0.2F - anim2 * 0.12F, -0.15F - anim * 0.13F);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(76.0F - (10.0F * anim)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-16.0F - (8.0F * anim)));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-83.0F - (26.0F * anim)));
            }
            case "BlockHit" -> {
                matrices.translate(0.56F, -0.52F, -0.72F);
                float f = MathHelper.sin(swingProgress * swingProgress * (float) Math.PI);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(45.0F));
                float g = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(f * -20.0F));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(g * -20.0F));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(g * -80.0F));
                matrices.translate(0.4F, 0.2F, 0.2F);
                matrices.translate(-0.5F, 0.08F, 0.0F);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(20.0F));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-80.0F));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(20.0F));
            }
            default -> {
                // "None": faithful reproduction of the vanilla swing so the module is a no-op look.
                matrices.translate(0.56F, -0.52F + equipProgress * -0.6F, -0.72F);
                float f = -0.4F * MathHelper.sin(MathHelper.sqrt(swingProgress) * 3.1415927F);
                float g = 0.2F * MathHelper.sin(MathHelper.sqrt(swingProgress) * 6.2831855F);
                float h = -0.2F * MathHelper.sin(swingProgress * 3.1415927F);
                matrices.translate(f, g, h);
                int i = arm == Arm.RIGHT ? 1 : -1;
                float f2 = MathHelper.sin(swingProgress * swingProgress * 3.1415927F);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) i * (45.0F + f2 * -20.0F)));
                float g2 = MathHelper.sin(MathHelper.sqrt(swingProgress) * 3.1415927F);
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) i * g2 * -20.0F));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(g2 * -80.0F));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) i * -45.0F));
            }
        }
    }
}

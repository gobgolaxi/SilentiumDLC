package me.everyone.silentium.client.module.impl.combat;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.util.combat.ElytraPredictUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
/**
 * Elytra aim prediction for KillAura — port of Stich {@code ElytraTarget} settings +
 * {@code ElytraComponent} predict math.
 *
 * <p>When disabled, KillAura aims at the real hitbox without lead / overtake.
 */
@ModuleAdd(
    name = "ElytraPredict",
    description = "Elytra aim prediction / overtake for KillAura (Stich ElytraTarget)",
    category = Category.COMBAT
)
public final class ElytraPredictModule extends Module {
    private final BooleanSetting chase = addSetting(new BooleanSetting(
        "Chase",
        "Enable elytra pursuit / lead while both sides glide (Stich \"Перегонять\")",
        true
    ));
    private final ModeSetting mode = addSetting(new ModeSetting(
        "Mode",
        "Predict algorithm (Stich ElytraTarget modes)",
        "ReallyWorld",
        java.util.List.of("ReallyWorld", "Motion", "Default"),
        chase::getValue
    ));
    private final NumberSetting strength = addSetting(new NumberSetting(
        "Strength",
        "Predict / overtake distance along target path (Stich \"Сила предикта\")",
        2.7D,
        1.0D,
        5.0D,
        0.1D,
        chase::getValue
    ));
    private final NumberSetting predictTicks = addSetting(new NumberSetting(
        "PredictTicks",
        "Physics lead ticks for Default mode and range checks",
        2.0D,
        1.0D,
        4.0D,
        0.1D,
        () -> chase.getValue() && "Default".equals(mode.getValue())
    ));
    private final NumberSetting overtakeStrength = addSetting(new NumberSetting(
        "Overtake",
        "Extra look-forward blocks in ReallyWorld mode (Stich +2.0)",
        2.0D,
        0.5D,
        6.0D,
        0.1D,
        () -> chase.getValue() && "ReallyWorld".equals(mode.getValue())
    ));
    private final BooleanSetting visualReverse = addSetting(new BooleanSetting(
        "VisualReverse",
        "180° turn when you fly past the target (Stich \"Разворот на 180\")",
        false,
        chase::getValue
    ));
    private final BooleanSetting show3DBox = addSetting(new BooleanSetting(
        "3DBox",
        "Render a 3D box at the elytra predict aim point",
        false,
        chase::getValue
    ));


    public static ElytraPredictModule get() {
        return SilentiumCore.getInstance().getModuleManager()
            .getByClass(ElytraPredictModule.class)
            .orElse(null);
    }

    public static boolean isActive() {
        ElytraPredictModule module = get();
        return module != null && module.isEnabled() && module.isChaseEnabled();
    }

    @EventHandler
    private void onTick(TickEvent event) {
        if (!isEnabled()) {
            return;
        }

        MinecraftClient client = event.getClient();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            ElytraPredictUtil.reset();
            return;
        }

        KillAuraModule aura = SilentiumCore.getInstance().getModuleManager()
            .getByClass(KillAuraModule.class)
            .orElse(null);
        LivingEntity target = aura != null ? aura.getTarget() : null;
        if (target == null) {
            ElytraPredictUtil.reset();
            return;
        }

        ElytraPredictUtil.tick(player, target, this);
    }

    @Override
    protected void onDisable() {
        ElytraPredictUtil.reset();
    }

    public boolean isChaseEnabled() {
        return chase.getValue();
    }

    public String getMode() {
        return mode.getValue();
    }

    public float getStrength() {
        return strength.getValue().floatValue();
    }

    public float getPredictTicks() {
        return predictTicks.getValue().floatValue();
    }

    public double getOvertakeStrength() {
        return overtakeStrength.getValue();
    }

    /** Back-compat: older callers treated overtake as a boolean toggle. */
    public boolean isOvertake() {
        return isChaseEnabled() && "ReallyWorld".equals(getMode());
    }

    public boolean isVisualReverse() {
        return visualReverse.getValue();
    }

    public boolean usesVisualReverseLogic() {
        String m = getMode();
        return "ReallyWorld".equals(m) || "Motion".equals(m);
    }

    public boolean show3DBox() {
        return show3DBox.getValue();
    }
}

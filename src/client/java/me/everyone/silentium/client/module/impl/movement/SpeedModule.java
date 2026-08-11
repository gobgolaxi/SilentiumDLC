package me.everyone.silentium.client.module.impl.movement;

import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.mixin.client.EntityAccessor;
import me.everyone.silentium.mixin.client.RenderTickCounterAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.math.Vec3d;
/**
 * Ghost-elytra flight — reproduces the "died in glide, respawned in another
 * world, animation stuck" bug. The player gets vanilla elytra physics without
 * an equipped elytra: the fall-flying flag is forced on each tick and the
 * vanilla movement code handles the rest.
 *
 * <p>On activation, a two-phase tick-time bypass runs first:
 * <ol>
 *   <li>{@code SLOW}  — tickTime multiplied by {@code TimerRatio} for
 *                       {@code TimerTicks} ticks (perceived slow-mo).</li>
 *   <li>{@code FAST}  — tickTime multiplied by {@code 1 / TimerRatio} for
 *                       the same duration — parallel inverse ratio, so on
 *                       average real-time isn't skewed but movement packets
 *                       burst out during the FAST phase.</li>
 * </ol>
 * After both phases, tickTime is restored and normal ghost-glide runs.
 */
@ModuleAdd(
    name = "Speed",
    description = "Ghost-elytra flight with a timer-bypass activation ramp",
    category = Category.MOVEMENT
)
public final class SpeedModule extends Module {

    /** Yarn 1.21.4: {@code Entity.GLIDING_FLAG_INDEX = 7}. */
    private static final int GLIDING_FLAG_INDEX = 7;
    /** Vanilla default: 50 ms/tick = 20 TPS. */
    private static final float DEFAULT_TICK_TIME = 50.0F;

    private final NumberSetting takeoffLift = addSetting(new NumberSetting(
        "TakeoffLift", "Vertical velocity kick when the pseudo-glide starts",
        0.42D, 0.0D, 1.2D, 0.02D));

    private final BooleanSetting timerBypass = addSetting(new BooleanSetting(
        "TimerBypass", "Slow tick-time then speed it back up on activation", true));
    private final NumberSetting timerRatio = addSetting(new NumberSetting(
        "TimerRatio", "Slow-phase multiplier (0.5 = half speed, then 2.0x fast)",
        0.5D, 0.15D, 0.95D, 0.05D, timerBypass::getValue));
    private final NumberSetting timerTicks = addSetting(new NumberSetting(
        "TimerTicks", "Ticks the SLOW phase lasts (FAST phase runs the same)",
        10.0D, 2.0D, 40.0D, 1.0D, timerBypass::getValue));

    /** True while the module is enabled and we've already applied the lift. */
    private boolean hasLifted;

    // ── timer-bypass state ──
    private enum TimerPhase { NONE, SLOW, FAST }
    private TimerPhase timerPhase = TimerPhase.NONE;
    private int timerPhaseTicksRemaining;
    private float savedTickTime = DEFAULT_TICK_TIME;


    @Override
    protected void onEnable() {
        hasLifted = false;

        if (timerBypass.getValue()) {
            savedTickTime = getCurrentTickTime();
            timerPhase = TimerPhase.SLOW;
            timerPhaseTicksRemaining = timerTicks.getValue().intValue();
            applyTickTime(savedTickTime * timerRatio.getValue().floatValue());
        } else {
            timerPhase = TimerPhase.NONE;
        }
    }

    @Override
    protected void onDisable() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player != null) {
            ((EntityAccessor) player).Silentium$setFlag(GLIDING_FLAG_INDEX, false);
        }
        hasLifted = false;
        // Always put tickTime back — don't leave the game running fast/slow.
        restoreTickTime();
    }

    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }

        // Advance the timer-bypass state machine every tick regardless of
        // ground/vehicle so it always finishes cleanly.
        tickTimerBypass();

        if (player.isSpectator() || player.hasVehicle()) {
            return;
        }

        // Force the glide flag ON every tick so it survives entity data sync.
        ((EntityAccessor) player).Silentium$setFlag(GLIDING_FLAG_INDEX, true);
        player.fallDistance = 0.0F;

        // Takeoff lift — once per airborne cycle.
        if (player.isOnGround()) {
            hasLifted = false;
        } else if (!hasLifted) {
            double lift = takeoffLift.getValue();
            if (lift > 0.0D) {
                Vec3d v = player.getVelocity();
                player.setVelocity(v.x, Math.max(v.y, 0.0D) + lift, v.z);
                player.velocityDirty = true;
            }
            hasLifted = true;
        }
    }

    // ── timer bypass ──

    private void tickTimerBypass() {
        if (timerPhase == TimerPhase.NONE) {
            return;
        }
        timerPhaseTicksRemaining--;
        if (timerPhaseTicksRemaining > 0) {
            return;
        }

        if (timerPhase == TimerPhase.SLOW) {
            // Slow phase done → invert the ratio for the same duration.
            float ratio = timerRatio.getValue().floatValue();
            float inverse = ratio > 0.0F ? 1.0F / ratio : 1.0F;
            applyTickTime(savedTickTime * inverse);
            timerPhase = TimerPhase.FAST;
            timerPhaseTicksRemaining = timerTicks.getValue().intValue();
        } else {
            // Fast phase done → restore normal tick time.
            restoreTickTime();
            timerPhase = TimerPhase.NONE;
        }
    }

    // ── tick-time helpers ──

    private float getCurrentTickTime() {
        RenderTickCounter counter = MinecraftClient.getInstance().getRenderTickCounter();
        if (counter instanceof RenderTickCounterAccessor accessor) {
            return accessor.Silentium$getTickTime();
        }
        return DEFAULT_TICK_TIME;
    }

    private void applyTickTime(float millisPerTick) {
        RenderTickCounter counter = MinecraftClient.getInstance().getRenderTickCounter();
        if (counter instanceof RenderTickCounterAccessor accessor) {
            accessor.Silentium$setTickTime(Math.max(1.0F, millisPerTick));
        }
    }

    private void restoreTickTime() {
        applyTickTime(savedTickTime > 0.0F ? savedTickTime : DEFAULT_TICK_TIME);
    }
}

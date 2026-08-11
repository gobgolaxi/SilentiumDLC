package me.everyone.silentium.client.util.combat;

import me.everyone.silentium.client.api.event.events.MoveInputEvent;
import net.minecraft.util.math.MathHelper;

/**
 * Shared free movement-correction: remaps WASD so the player still moves in the
 * intended world direction while server-side look is rotated.
 */
@dev.raiska.j2c.NativeAnnotation
public final class FreeMovementUtil {
    private FreeMovementUtil() {
    }

    public static final class State {
        public float lastSourceForward;
        public float lastSourceStrafe;
        public float lastForward;
        public float lastStrafe;
        public boolean hasLast;

        public void reset() {
            hasLast = false;
        }
    }

    public static void apply(MoveInputEvent event, float playerYaw, float movementYaw, State state) {
        float forward = event.getForward();
        float strafe = event.getStrafe();
        if (forward == 0.0F && strafe == 0.0F) {
            state.hasLast = false;
            return;
        }

        double targetAngle = MathHelper.wrapDegrees(Math.toDegrees(direction(playerYaw, forward, strafe)));
        float bestForward = 0.0F;
        float bestStrafe = 0.0F;
        float smallestDifference = Float.MAX_VALUE;

        for (float testForward = -1.0F; testForward <= 1.0F; testForward++) {
            for (float testStrafe = -1.0F; testStrafe <= 1.0F; testStrafe++) {
                if (testForward == 0.0F && testStrafe == 0.0F) {
                    continue;
                }
                double testAngle = MathHelper.wrapDegrees(Math.toDegrees(direction(movementYaw, testForward, testStrafe)));
                float difference = Math.abs(MathHelper.wrapDegrees((float) (targetAngle - testAngle)));
                if (difference < smallestDifference) {
                    smallestDifference = difference;
                    bestForward = testForward;
                    bestStrafe = testStrafe;
                }
            }
        }

        if (state.hasLast
            && forward == state.lastSourceForward
            && strafe == state.lastSourceStrafe) {
            double previousAngle = MathHelper.wrapDegrees(Math.toDegrees(
                direction(movementYaw, state.lastForward, state.lastStrafe)));
            float previousDifference = Math.abs(MathHelper.wrapDegrees((float) (targetAngle - previousAngle)));
            if (previousDifference <= smallestDifference + 3.0F) {
                bestForward = state.lastForward;
                bestStrafe = state.lastStrafe;
            }
        }

        state.lastSourceForward = forward;
        state.lastSourceStrafe = strafe;
        state.lastForward = bestForward;
        state.lastStrafe = bestStrafe;
        state.hasLast = true;

        event.setForward(bestForward);
        event.setStrafe(bestStrafe);
    }

    private static double direction(float yaw, float forward, float strafe) {
        if (forward < 0.0F) {
            yaw += 180.0F;
        }
        float forwardFactor = forward < 0.0F ? -0.5F : (forward > 0.0F ? 0.5F : 1.0F);
        if (strafe > 0.0F) {
            yaw -= 90.0F * forwardFactor;
        }
        if (strafe < 0.0F) {
            yaw += 90.0F * forwardFactor;
        }
        return Math.toRadians(yaw);
    }
}

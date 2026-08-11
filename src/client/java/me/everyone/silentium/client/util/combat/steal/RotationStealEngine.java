package me.everyone.silentium.client.util.combat.steal;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.util.combat.javelin.MultipointUtils;
import me.everyone.silentium.client.util.combat.javelin.Rotation;
import me.everyone.silentium.client.util.combat.javelin.RotationUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Watches another player's head rotations (on-target + off-target / otvod),
 * trains a small MLP, saves named profiles to disk, and drives Steal aura mode.
 */
@dev.raiska.j2c.NativeAnnotation
public final class RotationStealEngine {
    public enum Phase {
        IDLE,
        SAMPLING,
        TRAINING,
        READY
    }

    /** Need a lot of frames so aim + post-hit parks are both represented. */
    private static final int MIN_SAMPLES = 400;
    private static final int TARGET_SAMPLES = 900;
    private static final int MAX_SAMPLES = 1600;
    private static final int TRAIN_EPOCHS = 64;
    /** Heavy batches so training does not sit on 70% for minutes. */
    private static final int TRAIN_BATCHES_PER_TICK = 120;
    private static final int[] HIDDEN_LAYERS = {56, 40, 24};
    /** Blend: higher = more real donor frames (k-NN), lower = smoother MLP. */
    private static final float KNN_BLEND = 0.78F;
    private static final double STEAL_AIM_RANGE = 7.5D;

    private static final double COMBAT_RANGE = 7.0D;
    private static final double MEMORY_RANGE = 14.0D;
    private static final float COMBAT_FOV = 52.0F;
    /** Remember last combat target this many ticks after look leaves them (otvod window). */
    private static final int TARGET_MEMORY_TICKS = 55;

    private final RotationStealStorage storage = new RotationStealStorage();

    private Phase phase = Phase.IDLE;
    private String sourceName;
    private String profileName;
    private final List<RotationSample> samples = new ArrayList<>();
    private final RotationKnnBank knnBank = new RotationKnnBank();
    private SimpleMlp network;

    private float lastSourceYaw;
    private float lastSourcePitch;
    /** Continuous yaw (not wrapped) so 360° spins accumulate as large steps. */
    private float sourceUnwrappedYaw;
    private boolean hasSourceUnwrapped;
    private float lastDeltaYaw;
    private float lastDeltaPitch;
    private float prev2DeltaYaw;
    private float prev2DeltaPitch;
    /** How many consecutive large same-sign yaw steps (spin streak). */
    private int spinStreak;
    private float spinSign;
    private boolean hasLastSource;
    private float[] pendingFeatures;
    private boolean pendingOnTarget;
    private float pendingU;
    private float pendingV;
    private float pendingW;
    private boolean pendingRayHit;
    private boolean pendingHasAim;
    /** Runtime spin playback (our KA yaw, unwrapped steps). */
    private int playSpinTicks;
    private float playSpinSign;

    private LivingEntity rememberedTarget;
    private int rememberedTargetTicks;
    private int ticksSinceLocked;

    private int onTargetCount;
    private int offTargetCount;
    private int ticksWithoutLookTarget;

    private int trainEpoch;
    private int trainCursor;
    private float lastLoss = 1.0F;
    private int lastProgressBucket = -1;
    private long lastProgressMessageAt;
    private int idleCombatTicks;

    private String stolenFrom;
    private String activeProfileName;
    private long readyAt;

    public void initialize(Path runDirectory) {
        storage.initialize(me.everyone.silentium.client.api.storage.StoragePaths.stealRotationsDirectory(runDirectory));
    }

    public RotationStealStorage getStorage() {
        return storage;
    }

    public Phase getPhase() {
        return phase;
    }

    public boolean isReady() {
        return phase == Phase.READY && network != null;
    }

    public boolean isBusy() {
        return phase == Phase.SAMPLING || phase == Phase.TRAINING;
    }

    public String getSourceName() {
        return sourceName;
    }

    public String getProfileName() {
        return profileName != null ? profileName : activeProfileName;
    }

    public String getStolenFrom() {
        return stolenFrom;
    }

    public String getActiveProfileName() {
        return activeProfileName;
    }

    public float getProgressPercent() {
        return switch (phase) {
            case IDLE -> network != null ? 100.0F : 0.0F;
            case SAMPLING -> {
                // 0–70% for collection; past target still climbs slowly so it never "freezes" at 70.
                float base = MathHelper.clamp(samples.size() / (float) TARGET_SAMPLES, 0.0F, 1.0F) * 68.0F;
                if (samples.size() > TARGET_SAMPLES) {
                    float overflow = MathHelper.clamp(
                        (samples.size() - TARGET_SAMPLES) / (float) Math.max(1, MAX_SAMPLES - TARGET_SAMPLES),
                        0.0F, 1.0F
                    );
                    base = 68.0F + overflow * 2.0F; // 68–70 while finishing
                }
                yield base;
            }
            case TRAINING -> {
                float sampleN = Math.max(1, samples.size());
                float epochFrac = trainEpoch + MathHelper.clamp(trainCursor / sampleN, 0.0F, 0.999F);
                yield 70.0F + MathHelper.clamp(epochFrac / (float) TRAIN_EPOCHS, 0.0F, 1.0F) * 30.0F;
            }
            case READY -> 100.0F;
        };
    }

    public String describeStatus() {
        return switch (phase) {
            case IDLE -> activeProfileName != null
                ? "Ready profile \"" + activeProfileName + "\" (from " + stolenFrom + ")"
                : "Steal idle — .stealrotation \"nick\" \"profile\"";
            case SAMPLING -> String.format(Locale.ROOT,
                "Sampling %s → \"%s\": %d/%d (on=%d off=%d) %.0f%%",
                sourceName, profileName, samples.size(), TARGET_SAMPLES, onTargetCount, offTargetCount, getProgressPercent());
            case TRAINING -> String.format(Locale.ROOT,
                "Training \"%s\" epoch %d/%d loss=%.4f (%.0f%%)",
                profileName, trainEpoch, TRAIN_EPOCHS, lastLoss, getProgressPercent());
            case READY -> String.format(Locale.ROOT,
                "Ready — profile \"%s\" from %s (on=%d off=%d loss=%.4f)",
                activeProfileName != null ? activeProfileName : "?",
                stolenFrom != null ? stolenFrom : "?",
                onTargetCount, offTargetCount, lastLoss);
        };
    }

    /**
     * Start sampling {@code playerName}; after training the model is saved as {@code profileName}.
     */
    public synchronized boolean startSteal(String playerName, String profileName) {
        if (playerName == null || playerName.isBlank()) {
            return false;
        }
        String nick = playerName.replace("\"", "").trim();
        String profile = RotationStealStorage.sanitizeName(profileName);
        if (nick.isEmpty()) {
            return false;
        }
        if (profile.isEmpty()) {
            profile = RotationStealStorage.sanitizeName(nick + "_rot");
        }

        resetSessionKeepActive(false);
        this.sourceName = nick;
        this.profileName = profile;
        this.phase = Phase.SAMPLING;
        chat("Steal: ловлю " + nick + " → профиль §e\"" + profile + "\"§f");
        chat("Сэмплы: aim + отводы (цель помнится " + (TARGET_MEMORY_TICKS / 20) + "с). Нужно ~" + TARGET_SAMPLES + " кадров.");
        chat("Прогресс: 0%");
        return true;
    }

    public synchronized void stop() {
        if (phase == Phase.IDLE) {
            chat("Steal: нечего останавливать");
            return;
        }
        if (phase == Phase.READY) {
            chat("Steal: уже готово (\"" + activeProfileName + "\"). Сброс модели: .stealrotation clear");
            return;
        }
        // SAMPLING / TRAINING — abort completely (never keep a half-trained net as READY).
        String was = sourceName;
        String prof = profileName;
        String stage = phase == Phase.TRAINING ? "обучение" : "сэмплинг";
        resetSessionKeepActive(false);
        chat("Steal: " + stage + " остановлен"
            + (was != null ? " (" + was + (prof != null ? " → " + prof : "") + ")" : "")
            + ". Файлы на диске не тронуты.");
    }

    public synchronized void clear() {
        resetSessionKeepActive(false);
        chat("Steal: активная модель сброшена (файлы на диске не тронуты — .stealrotation list)");
    }

    public synchronized boolean loadProfile(String name) {
        String cleaned = RotationStealStorage.sanitizeName(name);
        if (cleaned.isEmpty()) {
            chat("Steal: укажи имя профиля");
            return false;
        }
        if (isBusy()) {
            chat("Steal: сейчас идёт сбор/обучение — .stealrotation stop");
            return false;
        }
        try {
            StolenRotationProfile profile = storage.load(cleaned);
            if (profile == null) {
                chat("Steal: профиль не найден: " + cleaned);
                return false;
            }
            applyProfile(profile);
            chat(String.format(Locale.ROOT,
                "Steal: загружен \"%s\" (from %s, samples=%d, on=%d, off=%d)",
                profile.name(), profile.stolenFrom(), profile.sampleCount(),
                profile.onTargetSamples(), profile.offTargetSamples()));
            return true;
        } catch (Exception e) {
            chat("Steal: ошибка загрузки: " + e.getMessage());
            return false;
        }
    }

    public synchronized boolean deleteProfile(String name) {
        String cleaned = RotationStealStorage.sanitizeName(name);
        if (cleaned.isEmpty()) {
            return false;
        }
        try {
            boolean deleted = storage.delete(cleaned);
            if (deleted && cleaned.equalsIgnoreCase(activeProfileName)) {
                resetSessionKeepActive(false);
            }
            chat(deleted ? "Steal: удалён профиль \"" + cleaned + "\"" : "Steal: нет файла \"" + cleaned + "\"");
            return deleted;
        } catch (Exception e) {
            chat("Steal: delete fail: " + e.getMessage());
            return false;
        }
    }

    public List<String> listProfiles() {
        return storage.listNames();
    }

    public synchronized Rotation predict(ClientPlayerEntity player, LivingEntity target, float lastYaw, float lastPitch) {
        if (!isReady() || network == null || player == null || target == null) {
            return null;
        }

        Vec3d eye = player.getEyePos();
        Box box = target.getBoundingBox();
        double reach = Math.max(STEAL_AIM_RANGE, player.distanceTo(target) + 1.5D);

        HitboxAimMath.AimOnBox curAim = HitboxAimMath.resolveFromAngles(eye, lastYaw, lastPitch, box, reach);
        float[] features = buildFeatures(
            eye, lastYaw, lastPitch,
            lastDeltaYaw, lastDeltaPitch, prev2DeltaYaw, prev2DeltaPitch,
            target, player.getHandSwingProgress(1.0F), true, 0,
            lastDeltaYaw, spinStreak, curAim
        );

        float[] knn = knnBank.query(features);
        float[] mlp = network.forward(features);
        float knnW = features[17] > 0.45F || playSpinTicks > 0 ? 0.90F : KNN_BLEND;
        float[] out = blendLabels(mlp, knn, knnW);

        // Full multipoint: predicted UVW on hitbox.
        float u = RotationSample.labelToUv(out[0]);
        float v = RotationSample.labelToUv(out[1]);
        float w = RotationSample.labelToUv(out[2]);
        float[] uvw = HitboxAimMath.inwardUvw(u, v, w, 0.06F);
        Vec3d stealPoint = HitboxAimMath.pointFromUvw(box, uvw[0], uvw[1], uvw[2]);
        Rotation toPoint = RotationUtil.fromVec3d(stealPoint.subtract(eye));

        float donorStepYaw = MathHelper.clamp(out[3] * RotationSample.STEP_SCALE, -170.0F, 170.0F);
        float donorStepPitch = MathHelper.clamp(out[4] * RotationSample.STEP_SCALE, -60.0F, 60.0F);
        boolean wantLookHit = out[5] >= 0.35F;

        boolean spinFrame = Math.abs(donorStepYaw) >= 26.0F
            || features[17] >= 0.5F
            || (playSpinTicks > 0 && Math.signum(donorStepYaw) == playSpinSign && Math.abs(donorStepYaw) >= 14.0F);

        float stepYaw;
        float stepPitch;

        if (spinFrame) {
            stepYaw = donorStepYaw;
            stepPitch = donorStepPitch * 0.70F;
            if (Math.abs(stepYaw) < 18.0F && playSpinTicks > 0) {
                stepYaw = playSpinSign * Math.max(22.0F, Math.abs(lastDeltaYaw) * 0.92F);
            }
            playSpinSign = Math.signum(stepYaw) != 0.0F ? Math.signum(stepYaw) : playSpinSign;
            playSpinTicks = Math.min(24, playSpinTicks + 1);
            spinStreak = Math.min(40, spinStreak + 1);
            spinSign = playSpinSign;
        } else {
            playSpinTicks = Math.max(0, playSpinTicks - 2);
            if (playSpinTicks == 0) {
                spinStreak = Math.max(0, spinStreak - 1);
            }

            float toDesYaw = MathHelper.wrapDegrees(toPoint.getYaw() - lastYaw);
            float toDesPitch = toPoint.getPitch() - lastPitch;
            float needMag = (float) Math.hypot(toDesYaw, toDesPitch);
            float maxStep = MathHelper.clamp(Math.max(Math.abs(donorStepYaw), 3.0F), 3.0F, 58.0F);
            if (needMag < 1.0E-3F) {
                stepYaw = donorStepYaw * 0.35F;
                stepPitch = donorStepPitch * 0.35F;
            } else {
                float scale = Math.min(1.0F, maxStep / needMag);
                if (needMag > 40.0F) {
                    scale = Math.min(1.0F, (maxStep * 1.4F) / needMag);
                }
                // Multipoint point is primary; donor step only flavors the path.
                stepYaw = toDesYaw * scale * 0.88F + donorStepYaw * 0.12F;
                stepPitch = toDesPitch * scale * 0.88F + donorStepPitch * 0.12F;
            }

            // AC safety: if donor usually looked at the box (or we need a hit), force look-on-target.
            float nextYaw = lastYaw + stepYaw;
            float nextPitch = MathHelper.clamp(lastPitch + stepPitch, -89.0F, 89.0F);
            boolean hits = HitboxAimMath.rayHitsBox(eye, nextYaw, nextPitch, box, reach);
            if ((wantLookHit || player.getAttackCooldownProgress(0.0F) >= 0.85F) && !hits) {
                // Snap harder onto stolen multipoint so we never swing blind.
                float fixYaw = MathHelper.wrapDegrees(toPoint.getYaw() - lastYaw);
                float fixPitch = toPoint.getPitch() - lastPitch;
                float fixMag = (float) Math.hypot(fixYaw, fixPitch);
                if (fixMag > 1.0E-3F) {
                    float fixScale = Math.min(1.0F, Math.max(maxStep, 18.0F) / fixMag);
                    stepYaw = fixYaw * fixScale;
                    stepPitch = fixPitch * fixScale;
                }
            }
        }

        float yaw = lastYaw + stepYaw;
        float pitch = MathHelper.clamp(lastPitch + stepPitch, -89.0F, 89.0F);
        float gcd = Rotation.gcd();
        if (gcd > 1.0E-6F && Math.abs(stepYaw) < 40.0F) {
            yaw -= (yaw - lastYaw) % gcd;
            pitch -= (pitch - lastPitch) % gcd;
        }

        prev2DeltaYaw = lastDeltaYaw;
        prev2DeltaPitch = lastDeltaPitch;
        lastDeltaYaw = stepYaw;
        lastDeltaPitch = stepPitch;
        return new Rotation(yaw, pitch);
    }

    /**
     * True when current (or server) look actually intersects the target hitbox.
     * Used by KillAura so Steal never swings while looking past the enemy.
     */
    public static boolean isLookingAtTarget(ClientPlayerEntity player, LivingEntity target, float yaw, float pitch, double range) {
        if (player == null || target == null) {
            return false;
        }
        return HitboxAimMath.rayHitsBox(player.getEyePos(), yaw, pitch, target.getBoundingBox(), range + 0.05D);
    }

    private static float[] blendLabels(float[] mlp, float[] knn, float knnWeight) {
        float[] out = new float[RotationSample.LABEL_COUNT];
        if (knn == null) {
            System.arraycopy(mlp, 0, out, 0, out.length);
            return out;
        }
        float w = MathHelper.clamp(knnWeight, 0.0F, 1.0F);
        for (int i = 0; i < out.length; i++) {
            float m = i < mlp.length ? mlp[i] : 0.0F;
            float k = i < knn.length ? knn[i] : m;
            out[i] = m * (1.0F - w) + k * w;
        }
        return out;
    }

    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        if (client.player == null || client.world == null) {
            return;
        }

        // Entire pipeline is tick-driven; keep phase transitions atomic with command calls.
        synchronized (this) {
            switch (phase) {
                case SAMPLING -> tickSample(client);
                case TRAINING -> tickTrain();
                default -> {
                }
            }
        }
    }

    private void tickSample(MinecraftClient client) {
        PlayerEntity source = findSource(client);
        if (source == null) {
            idleCombatTicks++;
            if (idleCombatTicks % 40 == 0) {
                chat("Steal: жду \"" + sourceName + "\" в мире… (" + formatProgress() + ")");
            }
            return;
        }
        idleCombatTicks = 0;

        float yawWrapped = source.headYaw;
        float pitch = source.getPitch();
        // Continuous yaw: each frame add shortest delta so multi-revolution spins stay large steps.
        float dYaw;
        if (!hasSourceUnwrapped) {
            sourceUnwrappedYaw = yawWrapped;
            dYaw = 0.0F;
            hasSourceUnwrapped = true;
        } else {
            dYaw = MathHelper.wrapDegrees(yawWrapped - lastSourceYaw);
            // Only reject true teleports (~180+ snap flip); spins are continuous <180/tick.
            if (Math.abs(dYaw) > 179.0F) {
                dYaw = 0.0F;
                sourceUnwrappedYaw = yawWrapped;
            } else {
                sourceUnwrappedYaw += dYaw;
            }
        }
        float yaw = sourceUnwrappedYaw;

        LivingEntity lookTarget = findLookTarget(client, source, yawWrapped, pitch);
        updateRememberedTarget(source, lookTarget);
        if (lookTarget != null) {
            ticksWithoutLookTarget = 0;
        } else {
            ticksWithoutLookTarget++;
        }

        LivingEntity refTarget = lookTarget != null ? lookTarget : rememberedTarget;
        boolean onTarget = lookTarget != null;
        if (onTarget) {
            ticksSinceLocked = 0;
        } else if (refTarget != null) {
            ticksSinceLocked = Math.min(ticksSinceLocked + 1, TARGET_MEMORY_TICKS);
        } else {
            ticksSinceLocked = TARGET_MEMORY_TICKS;
        }

        // Spin streak from continuous same-sign yaw velocity.
        if (Math.abs(dYaw) >= 22.0F) {
            float sign = Math.signum(dYaw);
            if (sign == spinSign || spinStreak == 0) {
                spinStreak = Math.min(48, spinStreak + 1);
                spinSign = sign;
            } else {
                spinStreak = 1;
                spinSign = sign;
            }
        } else {
            spinStreak = Math.max(0, spinStreak - 1);
        }

        // Commit previous frame: multipoint UV on box + unwrapped steps + look-hit.
        if (hasLastSource && pendingFeatures != null) {
            float dPitch = pitch - lastSourcePitch;
            if (Math.abs(dPitch) < 80.0F) {
                boolean idle = Math.abs(dYaw) < 0.04F && Math.abs(dPitch) < 0.04F;
                boolean isSpin = Math.abs(dYaw) >= 22.0F || spinStreak >= 2;
                boolean keepIdle = samples.size() < MIN_SAMPLES || ThreadLocalRandom.current().nextFloat() < 0.12F;
                if (!idle || keepIdle || isSpin) {
                    float u = pendingHasAim ? pendingU : 0.5F;
                    float v = pendingHasAim ? pendingV : 0.5F;
                    float ww = pendingHasAim ? pendingW : 0.5F;
                    // Re-resolve at current look when we still have a ref — more accurate multipoint.
                    if (refTarget != null) {
                        HitboxAimMath.AimOnBox nowAim = HitboxAimMath.resolveFromAngles(
                            source.getEyePos(), yawWrapped, pitch, refTarget.getBoundingBox(), STEAL_AIM_RANGE
                        );
                        u = nowAim.u();
                        v = nowAim.v();
                        ww = nowAim.w();
                        pendingRayHit = nowAim.rayHit();
                    }
                    float[] labels = new float[] {
                        RotationSample.uvToLabel(u),
                        RotationSample.uvToLabel(v),
                        RotationSample.uvToLabel(ww),
                        MathHelper.clamp(dYaw / RotationSample.STEP_SCALE, -2.0F, 2.0F),
                        MathHelper.clamp(dPitch / RotationSample.STEP_SCALE, -2.0F, 2.0F),
                        pendingRayHit || (pendingHasAim && pendingOnTarget) ? 1.0F : 0.0F
                    };
                    samples.add(new RotationSample(pendingFeatures, labels));
                    if (pendingOnTarget) {
                        onTargetCount++;
                    } else {
                        offTargetCount++;
                    }
                    maybeReportProgress();
                }
            }
        }

        float dPitch = hasLastSource ? (pitch - lastSourcePitch) : 0.0F;
        float p2y = lastDeltaYaw;
        float p2p = lastDeltaPitch;

        if (refTarget != null) {
            Vec3d eye = source.getEyePos();
            HitboxAimMath.AimOnBox aim = HitboxAimMath.resolveFromAngles(
                eye, yawWrapped, pitch, refTarget.getBoundingBox(), STEAL_AIM_RANGE
            );
            pendingFeatures = buildFeatures(
                eye, yawWrapped, pitch, dYaw, dPitch, p2y, p2p,
                refTarget, source.getHandSwingProgress(1.0F), onTarget, ticksSinceLocked,
                dYaw, spinStreak, aim
            );
            pendingOnTarget = onTarget;
            pendingU = aim.u();
            pendingV = aim.v();
            pendingW = aim.w();
            pendingRayHit = aim.rayHit();
            pendingHasAim = true;
        } else {
            pendingFeatures = buildFreeLookFeatures(dYaw, dPitch, p2y, p2p, source.getHandSwingProgress(1.0F), spinStreak);
            pendingOnTarget = false;
            pendingHasAim = false;
            pendingRayHit = false;
        }

        prev2DeltaYaw = lastDeltaYaw;
        prev2DeltaPitch = lastDeltaPitch;
        lastDeltaYaw = dYaw;
        lastDeltaPitch = dPitch;
        lastSourceYaw = yawWrapped;
        lastSourcePitch = pitch;
        hasLastSource = true;

        if (shouldFinishSampling()) {
            chat(String.format(Locale.ROOT,
                "Steal: хватит сэмплов (%d, aim=%d, otvod=%d) — стартую обучение…",
                samples.size(), onTargetCount, offTargetCount));
            beginTraining();
        }
    }

    /**
     * Finish collection as soon as we hit the target count. Soft on/off quotas used to
     * block forever at 70% when the donor never looked away — that is fixed: quotas are
     * only used for an optional early stop, never as a hard gate past TARGET_SAMPLES.
     */
    private boolean shouldFinishSampling() {
        int n = samples.size();
        if (n >= MAX_SAMPLES) {
            return true;
        }
        // Main path: enough frames → train immediately (what users expect at ~900).
        if (n >= TARGET_SAMPLES) {
            return true;
        }
        if (n < MIN_SAMPLES) {
            return false;
        }
        // Early finish only if fight is over and we already have a usable mix.
        boolean fightIdle = rememberedTarget == null && lookTargetMissingRecently();
        if (fightIdle && n >= MIN_SAMPLES && onTargetCount >= 120) {
            return true;
        }
        return false;
    }

    private boolean lookTargetMissingRecently() {
        return ticksWithoutLookTarget >= 40;
    }

    private void updateRememberedTarget(PlayerEntity source, LivingEntity lookTarget) {
        if (lookTarget != null) {
            rememberedTarget = lookTarget;
            rememberedTargetTicks = TARGET_MEMORY_TICKS;
            return;
        }
        if (rememberedTarget == null) {
            return;
        }
        rememberedTargetTicks--;
        if (rememberedTargetTicks <= 0
            || !rememberedTarget.isAlive()
            || rememberedTarget.isRemoved()
            || source.squaredDistanceTo(rememberedTarget) > MEMORY_RANGE * MEMORY_RANGE) {
            rememberedTarget = null;
            rememberedTargetTicks = 0;
        }
    }

    private void beginTraining() {
        if (samples.isEmpty()) {
            chat("Steal: 0 сэмплов — обучение отменено");
            phase = Phase.IDLE;
            return;
        }
        if (phase == Phase.TRAINING || phase == Phase.READY) {
            return;
        }
        try {
            phase = Phase.TRAINING;
            trainEpoch = 0;
            trainCursor = 0;
            lastProgressBucket = -1;
            network = new SimpleMlp(RotationSample.FEATURE_COUNT, HIDDEN_LAYERS, RotationSample.LABEL_COUNT);
            network.resetOptimizer();
            chat(String.format(Locale.ROOT,
                "Steal: сэмплинг готов (%d: aim=%d otvod=%d) — учу сеть \"%s\"… %.0f%%",
                samples.size(), onTargetCount, offTargetCount, profileName, getProgressPercent()));
            // Kick a few batches immediately so chat does not sit on 70% for a full second.
            tickTrain();
        } catch (Throwable t) {
            phase = Phase.IDLE;
            network = null;
            chat("Steal: краш на старте обучения: " + t.getClass().getSimpleName() + " — " + t.getMessage());
        }
    }

    private void tickTrain() {
        if (phase != Phase.TRAINING) {
            return;
        }
        if (network == null || samples.isEmpty()) {
            chat("Steal: training aborted (empty buffer)");
            phase = Phase.IDLE;
            return;
        }

        try {
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            float lossSum = 0.0F;
            int steps = 0;
            // Cap work per tick so one train step does not freeze the client.
            int batches = Math.min(TRAIN_BATCHES_PER_TICK, Math.max(32, samples.size() / 4));
            for (int b = 0; b < batches; b++) {
                RotationSample sample = pickBalancedSample(rng);
                lossSum += network.trainSample(sample.features(), sample.labels(), 0.012F);
                steps++;
            }
            lastLoss = lossSum / Math.max(1, steps);
            trainCursor += steps;
            // One "epoch" ≈ one full pass over the buffer (approx).
            while (trainCursor >= samples.size()) {
                trainCursor -= samples.size();
                trainEpoch++;
            }
            maybeReportProgress();

            if (trainEpoch >= TRAIN_EPOCHS) {
                finishTraining();
            }
        } catch (Throwable t) {
            chat("Steal: ошибка обучения: " + t.getClass().getSimpleName() + " — " + t.getMessage());
            phase = Phase.IDLE;
            network = null;
        }
    }

    private RotationSample pickBalancedSample(ThreadLocalRandom rng) {
        boolean preferOff = offTargetCount > 0 && onTargetCount > 0
            && rng.nextFloat() < 0.42F;
        if (!preferOff) {
            return samples.get(rng.nextInt(samples.size()));
        }
        for (int attempt = 0; attempt < 12; attempt++) {
            RotationSample s = samples.get(rng.nextInt(samples.size()));
            if (!s.isOnTarget()) {
                return s;
            }
        }
        return samples.get(rng.nextInt(samples.size()));
    }

    private void finishTraining() {
        phase = Phase.READY;
        stolenFrom = sourceName;
        activeProfileName = profileName;
        readyAt = System.currentTimeMillis();

        // Compact memory for runtime k-NN + disk (old full buffer can be huge).
        List<RotationSample> toSave = compactBank(samples, 900);
        knnBank.buildFrom(new ArrayList<>(toSave));

        StolenRotationProfile profile = new StolenRotationProfile(
            profileName,
            stolenFrom,
            readyAt,
            samples.size(),
            onTargetCount,
            offTargetCount,
            lastLoss,
            network,
            toSave
        );

        boolean saved = false;
        try {
            saved = storage.save(profile);
        } catch (Exception e) {
            chat("Steal: не удалось сохранить файл: " + e.getMessage());
        }

        knnBank.buildFrom(toSave);
        samples.clear();

        chat(String.format(Locale.ROOT,
            "Steal: готово! \"%s\" from %s (loss=%.4f, aim=%d, otvod=%d, knn=%d)%s",
            activeProfileName, stolenFrom, lastLoss, onTargetCount, offTargetCount, knnBank.size(),
            saved ? " — сохранено" : ""));
        chat("Прогресс: 100%. KA → RotationMode Steal. load: .stealrotation load " + activeProfileName);
        chat("§7Нужен профиль v5 (full multipoint UV). Старые — пересними.");
    }

    private static List<RotationSample> compactBank(List<RotationSample> all, int max) {
        if (all.size() <= max) {
            return new ArrayList<>(all);
        }
        List<RotationSample> on = new ArrayList<>();
        List<RotationSample> off = new ArrayList<>();
        for (RotationSample s : all) {
            if (s.isOnTarget()) {
                on.add(s);
            } else {
                off.add(s);
            }
        }
        int offTake = Math.min(off.size(), Math.max(max / 4, 150));
        int onTake = Math.min(on.size(), max - offTake);
        List<RotationSample> out = new ArrayList<>(onTake + offTake);
        strideCopy(on, onTake, out);
        strideCopy(off, offTake, out);
        return out;
    }

    private static void strideCopy(List<RotationSample> src, int keep, List<RotationSample> dst) {
        if (src.isEmpty() || keep <= 0) {
            return;
        }
        if (src.size() <= keep) {
            dst.addAll(src);
            return;
        }
        double step = (src.size() - 1) / (double) Math.max(1, keep - 1);
        for (int i = 0; i < keep; i++) {
            dst.add(src.get(Math.min(src.size() - 1, (int) Math.round(i * step))));
        }
    }

    private void applyProfile(StolenRotationProfile profile) {
        phase = Phase.READY;
        network = profile.network();
        stolenFrom = profile.stolenFrom();
        activeProfileName = profile.name();
        profileName = profile.name();
        sourceName = profile.stolenFrom();
        onTargetCount = profile.onTargetSamples();
        offTargetCount = profile.offTargetSamples();
        lastLoss = profile.finalLoss();
        readyAt = profile.createdAt();
        samples.clear();
        knnBank.clear();
        if (!profile.memoryBank().isEmpty()) {
            knnBank.buildFrom(new ArrayList<>(profile.memoryBank()));
        }
        hasLastSource = false;
        pendingFeatures = null;
        pendingHasAim = false;
        pendingRayHit = false;
        rememberedTarget = null;
        lastDeltaYaw = lastDeltaPitch = prev2DeltaYaw = prev2DeltaPitch = 0.0F;
        hasSourceUnwrapped = false;
        spinStreak = 0;
        spinSign = 0.0F;
        playSpinTicks = 0;
        playSpinSign = 0.0F;
    }

    private float[] buildFeatures(
        Vec3d eye,
        float yaw,
        float pitch,
        float prevDeltaYaw,
        float prevDeltaPitch,
        float prev2Yaw,
        float prev2Pitch,
        LivingEntity target,
        float swing,
        boolean onTarget,
        int sinceLockedTicks,
        float instantYawStep,
        int streak,
        HitboxAimMath.AimOnBox aim
    ) {
        Rotation ideal = idealTo(eye, target);
        float errYaw = MathHelper.wrapDegrees(ideal.getYaw() - yaw);
        float errPitch = ideal.getPitch() - pitch;
        double dist = eye.distanceTo(target.getBoundingBox().getCenter());
        double height = eye.y - target.getY();
        Vec3d vel = target.getVelocity();
        float speed = (float) Math.sqrt(vel.x * vel.x + vel.z * vel.z);
        float aimMag = (float) Math.hypot(errYaw, errPitch);
        float spinVel = MathHelper.clamp(instantYawStep / RotationSample.STEP_SCALE, -2.0F, 2.0F);
        float spinActive = MathHelper.clamp(streak / 12.0F, 0.0F, 1.0F);
        if (Math.abs(instantYawStep) >= 22.0F) {
            spinActive = Math.max(spinActive, 0.65F);
        }
        float u = aim != null ? aim.u() : 0.5F;
        float v = aim != null ? aim.v() : 0.55F;
        float w = aim != null ? aim.w() : 0.5F;
        float hit = aim != null && aim.rayHit() ? 1.0F : 0.0F;

        return new float[] {
            MathHelper.clamp(errYaw / 180.0F, -1.0F, 1.0F),
            MathHelper.clamp(errPitch / 90.0F, -1.0F, 1.0F),
            MathHelper.clamp((float) (dist / 8.0D), 0.0F, 2.0F),
            MathHelper.clamp(prevDeltaYaw / RotationSample.STEP_SCALE, -2.0F, 2.0F),
            MathHelper.clamp(prevDeltaPitch / RotationSample.STEP_SCALE, -2.0F, 2.0F),
            MathHelper.clamp(prev2Yaw / RotationSample.STEP_SCALE, -2.0F, 2.0F),
            MathHelper.clamp(prev2Pitch / RotationSample.STEP_SCALE, -2.0F, 2.0F),
            MathHelper.clamp(speed / 1.2F, 0.0F, 2.0F),
            MathHelper.clamp((float) (height / 3.0D), -2.0F, 2.0F),
            MathHelper.clamp(swing * 2.0F, 0.0F, 1.0F),
            target instanceof PlayerEntity ? 1.0F : 0.0F,
            MathHelper.clamp((float) (vel.y / 0.6D), -1.5F, 1.5F),
            onTarget ? 1.0F : 0.0F,
            MathHelper.clamp(sinceLockedTicks / (float) TARGET_MEMORY_TICKS, 0.0F, 1.0F),
            MathHelper.clamp(aimMag / 90.0F, 0.0F, 2.0F),
            hit,
            spinVel,
            spinActive,
            RotationSample.uvToLabel(u),
            RotationSample.uvToLabel(v)
        };
    }

    private float[] buildFreeLookFeatures(float dYaw, float dPitch, float p2y, float p2p, float swing, int streak) {
        float spinVel = MathHelper.clamp(dYaw / RotationSample.STEP_SCALE, -2.0F, 2.0F);
        float spinActive = MathHelper.clamp(streak / 12.0F, 0.0F, 1.0F);
        if (Math.abs(dYaw) >= 22.0F) {
            spinActive = Math.max(spinActive, 0.65F);
        }
        return new float[] {
            0.0F, 0.0F, 1.5F,
            MathHelper.clamp(dYaw / RotationSample.STEP_SCALE, -2.0F, 2.0F),
            MathHelper.clamp(dPitch / RotationSample.STEP_SCALE, -2.0F, 2.0F),
            MathHelper.clamp(p2y / RotationSample.STEP_SCALE, -2.0F, 2.0F),
            MathHelper.clamp(p2p / RotationSample.STEP_SCALE, -2.0F, 2.0F),
            0.0F, 0.0F,
            MathHelper.clamp(swing * 2.0F, 0.0F, 1.0F),
            0.0F, 0.0F,
            0.0F, 1.0F,
            0.0F, 0.0F,
            spinVel, spinActive,
            0.0F, 0.0F
        };
    }

    private static Rotation idealTo(Vec3d eye, LivingEntity target) {
        Vec3d point = MultipointUtils.getNearestPoint(target, COMBAT_RANGE);
        return RotationUtil.fromVec3d(point.subtract(eye));
    }

    private LivingEntity findLookTarget(MinecraftClient client, PlayerEntity source, float yaw, float pitch) {
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        Vec3d eye = source.getEyePos();

        for (Entity entity : client.world.getEntities()) {
            if (!(entity instanceof LivingEntity living) || living == source || !living.isAlive()) {
                continue;
            }
            if (living instanceof ArmorStandEntity) {
                continue;
            }
            double dist = eye.distanceTo(living.getBoundingBox().getCenter());
            if (dist > COMBAT_RANGE) {
                continue;
            }

            Rotation to = idealTo(eye, living);
            float yawDiff = Math.abs(MathHelper.wrapDegrees(to.getYaw() - yaw));
            float pitchDiff = Math.abs(to.getPitch() - pitch);
            if (yawDiff > COMBAT_FOV || pitchDiff > COMBAT_FOV) {
                continue;
            }

            double aimScore = yawDiff * 1.35D + pitchDiff + dist * 2.0D;
            if (!(living instanceof PlayerEntity)) {
                aimScore += 4.0D;
            }
            if (aimScore < bestScore) {
                bestScore = aimScore;
                best = living;
            }
        }
        return best;
    }

    private PlayerEntity findSource(MinecraftClient client) {
        if (sourceName == null) {
            return null;
        }
        for (PlayerEntity player : client.world.getPlayers()) {
            if (player == client.player) {
                continue;
            }
            String name = player.getName().getString();
            if (name != null && name.equalsIgnoreCase(sourceName)) {
                return player;
            }
        }
        for (Entity entity : client.world.getEntities()) {
            if (entity instanceof PlayerEntity player && player != client.player) {
                String name = player.getName().getString();
                if (name != null && name.equalsIgnoreCase(sourceName)) {
                    return player;
                }
            }
        }
        return null;
    }

    private void maybeReportProgress() {
        int bucket = (int) (getProgressPercent() / 5.0F);
        long now = System.currentTimeMillis();
        if (bucket == lastProgressBucket && now - lastProgressMessageAt < 1800L) {
            return;
        }
        lastProgressBucket = bucket;
        lastProgressMessageAt = now;
        chat("Steal прогресс: " + formatProgress() + " — " + phaseLabel());
    }

    private String formatProgress() {
        return String.format(Locale.ROOT, "%.0f%%", getProgressPercent());
    }

    private String phaseLabel() {
        return switch (phase) {
            case SAMPLING -> String.format(Locale.ROOT,
                "сэмплы %d/%d (aim=%d otvod=%d) → \"%s\"",
                samples.size(), TARGET_SAMPLES, onTargetCount, offTargetCount, profileName);
            case TRAINING -> "учу сеть epoch " + trainEpoch + "/" + TRAIN_EPOCHS;
            case READY -> "готово \"" + activeProfileName + "\"";
            case IDLE -> "idle";
        };
    }

    private void resetSessionKeepActive(boolean keepReadyProfile) {
        SimpleMlp keepNet = keepReadyProfile ? network : null;
        String keepStolen = keepReadyProfile ? stolenFrom : null;
        String keepProfile = keepReadyProfile ? activeProfileName : null;
        float keepLoss = keepReadyProfile ? lastLoss : 1.0F;
        int keepOn = keepReadyProfile ? onTargetCount : 0;
        int keepOff = keepReadyProfile ? offTargetCount : 0;
        long keepReadyAt = keepReadyProfile ? readyAt : 0L;
        Phase keepPhase = keepReadyProfile && keepNet != null ? Phase.READY : Phase.IDLE;

        phase = keepPhase;
        sourceName = keepReadyProfile ? stolenFrom : null;
        profileName = keepProfile;
        samples.clear();
        if (!keepReadyProfile) {
            knnBank.clear();
        }
        network = keepNet;
        hasLastSource = false;
        pendingFeatures = null;
        pendingOnTarget = false;
        pendingHasAim = false;
        pendingRayHit = false;
        lastDeltaYaw = 0.0F;
        lastDeltaPitch = 0.0F;
        prev2DeltaYaw = 0.0F;
        prev2DeltaPitch = 0.0F;
        hasSourceUnwrapped = false;
        spinStreak = 0;
        spinSign = 0.0F;
        playSpinTicks = 0;
        playSpinSign = 0.0F;
        rememberedTarget = null;
        rememberedTargetTicks = 0;
        ticksSinceLocked = 0;
        onTargetCount = keepOn;
        offTargetCount = keepOff;
        trainEpoch = 0;
        trainCursor = 0;
        lastProgressBucket = -1;
        idleCombatTicks = 0;
        ticksWithoutLookTarget = 0;
        stolenFrom = keepStolen;
        activeProfileName = keepProfile;
        readyAt = keepReadyAt;
        lastLoss = keepLoss;
    }

    private static void chat(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendMessage(Text.literal("§d[Steal] §f" + message), false);
        } else if (client.inGameHud != null) {
            client.inGameHud.getChatHud().addMessage(Text.literal("§d[Steal] §f" + message));
        }
    }
}

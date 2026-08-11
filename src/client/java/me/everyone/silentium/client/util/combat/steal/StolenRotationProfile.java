package me.everyone.silentium.client.util.combat.steal;

import java.util.Collections;
import java.util.List;

/**
 * Metadata + trained network + compact k-NN memory for a saved stolen rotation.
 */
@dev.raiska.j2c.NativeAnnotation
public final class StolenRotationProfile {
    /** v5 = full multipoint UV + spin steps + look-hit flag + memory bank. */
    public static final int FORMAT_VERSION = 5;

    private final String name;
    private final String stolenFrom;
    private final long createdAt;
    private final int sampleCount;
    private final int onTargetSamples;
    private final int offTargetSamples;
    private final float finalLoss;
    private final SimpleMlp network;
    private final List<RotationSample> memoryBank;

    public StolenRotationProfile(
        String name,
        String stolenFrom,
        long createdAt,
        int sampleCount,
        int onTargetSamples,
        int offTargetSamples,
        float finalLoss,
        SimpleMlp network,
        List<RotationSample> memoryBank
    ) {
        this.name = name;
        this.stolenFrom = stolenFrom;
        this.createdAt = createdAt;
        this.sampleCount = sampleCount;
        this.onTargetSamples = onTargetSamples;
        this.offTargetSamples = offTargetSamples;
        this.finalLoss = finalLoss;
        this.network = network;
        this.memoryBank = memoryBank == null ? List.of() : List.copyOf(memoryBank);
    }

    public String name() {
        return name;
    }

    public String stolenFrom() {
        return stolenFrom;
    }

    public long createdAt() {
        return createdAt;
    }

    public int sampleCount() {
        return sampleCount;
    }

    public int onTargetSamples() {
        return onTargetSamples;
    }

    public int offTargetSamples() {
        return offTargetSamples;
    }

    public float finalLoss() {
        return finalLoss;
    }

    public SimpleMlp network() {
        return network;
    }

    public List<RotationSample> memoryBank() {
        return Collections.unmodifiableList(memoryBank);
    }
}

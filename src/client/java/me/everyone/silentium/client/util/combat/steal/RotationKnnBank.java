package me.everyone.silentium.client.util.combat.steal;

import java.util.ArrayList;
import java.util.List;

/**
 * Case-based memory of stolen frames. At inference time we blend the MLP with
 * the K nearest real samples so output stays close to motions the donor actually did.
 */
@dev.raiska.j2c.NativeAnnotation
public final class RotationKnnBank {
    private static final int MAX_BANK = 1200;
    private static final int K = 12;

    private final List<RotationSample> bank = new ArrayList<>();

    public void clear() {
        bank.clear();
    }

    public void buildFrom(List<RotationSample> samples) {
        bank.clear();
        if (samples == null || samples.isEmpty()) {
            return;
        }
        // Prefer a stratified mix: keep most on-target, force some otvod.
        List<RotationSample> on = new ArrayList<>();
        List<RotationSample> off = new ArrayList<>();
        for (RotationSample s : samples) {
            if (s.isOnTarget()) {
                on.add(s);
            } else {
                off.add(s);
            }
        }
        int budget = Math.min(MAX_BANK, samples.size());
        int offTake = Math.min(off.size(), Math.max(budget / 4, Math.min(off.size(), 200)));
        int onTake = Math.min(on.size(), budget - offTake);
        subsample(on, onTake);
        subsample(off, offTake);
        bank.addAll(on.subList(0, Math.min(onTake, on.size())));
        bank.addAll(off.subList(0, Math.min(offTake, off.size())));
    }

    private static void subsample(List<RotationSample> list, int keep) {
        if (list.size() <= keep || keep <= 0) {
            return;
        }
        // Stride sample to cover the whole fight timeline.
        List<RotationSample> picked = new ArrayList<>(keep);
        double step = (list.size() - 1) / (double) Math.max(1, keep - 1);
        for (int i = 0; i < keep; i++) {
            picked.add(list.get(Math.min(list.size() - 1, (int) Math.round(i * step))));
        }
        list.clear();
        list.addAll(picked);
    }

    public int size() {
        return bank.size();
    }

    /**
     * Inverse-distance weighted average of labels from K nearest samples.
     * Returns null if bank empty.
     */
    public float[] query(float[] features) {
        if (bank.isEmpty()) {
            return null;
        }
        int k = Math.min(K, bank.size());
        float[] bestDist = new float[k];
        int[] bestIdx = new int[k];
        for (int i = 0; i < k; i++) {
            bestDist[i] = Float.MAX_VALUE;
            bestIdx[i] = -1;
        }

        for (int i = 0; i < bank.size(); i++) {
            float dist = bank.get(i).knnDistanceSq(features);
            // insert into top-k
            for (int j = 0; j < k; j++) {
                if (dist < bestDist[j]) {
                    for (int s = k - 1; s > j; s--) {
                        bestDist[s] = bestDist[s - 1];
                        bestIdx[s] = bestIdx[s - 1];
                    }
                    bestDist[j] = dist;
                    bestIdx[j] = i;
                    break;
                }
            }
        }

        float[] out = new float[RotationSample.LABEL_COUNT];
        float wSum = 0.0F;
        for (int j = 0; j < k; j++) {
            if (bestIdx[j] < 0) {
                continue;
            }
            float w = 1.0F / (bestDist[j] + 1.0E-4F);
            float[] lab = bank.get(bestIdx[j]).labels();
            for (int c = 0; c < out.length; c++) {
                out[c] += lab[c] * w;
            }
            wSum += w;
        }
        if (wSum <= 1.0E-8F) {
            return bank.get(0).labels().clone();
        }
        for (int c = 0; c < out.length; c++) {
            out[c] /= wSum;
        }
        return out;
    }
}

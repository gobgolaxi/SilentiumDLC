package me.everyone.silentium.client.util.combat.steal;

import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Tiny fully-connected MLP with ReLU hidden layers, trained with Adam.
 * Weights can be exported/imported for stolen-rotation profiles on disk.
 */
@dev.raiska.j2c.NativeAnnotation
public final class SimpleMlp {
    private final int inputSize;
    private final int outputSize;
    private final int[] layerSizes;
    private final float[][][] weights;
    private final float[][] biases;
    private final float[][][] mW;
    private final float[][] mB;
    private final float[][][] vW;
    private final float[][] vB;
    private int adamStep;

    public SimpleMlp(int inputSize, int[] hidden, int outputSize) {
        this.inputSize = inputSize;
        this.outputSize = outputSize;
        this.layerSizes = new int[hidden.length + 2];
        this.layerSizes[0] = inputSize;
        System.arraycopy(hidden, 0, this.layerSizes, 1, hidden.length);
        this.layerSizes[this.layerSizes.length - 1] = outputSize;

        int layers = layerSizes.length - 1;
        weights = new float[layers][][];
        biases = new float[layers][];
        mW = new float[layers][][];
        vW = new float[layers][][];
        mB = new float[layers][];
        vB = new float[layers][];

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int l = 0; l < layers; l++) {
            int in = layerSizes[l];
            int out = layerSizes[l + 1];
            weights[l] = new float[out][in];
            biases[l] = new float[out];
            mW[l] = new float[out][in];
            vW[l] = new float[out][in];
            mB[l] = new float[out];
            vB[l] = new float[out];
            float scale = (float) Math.sqrt(2.0 / Math.max(1, in));
            for (int o = 0; o < out; o++) {
                for (int i = 0; i < in; i++) {
                    weights[l][o][i] = (float) (rng.nextGaussian() * scale);
                }
            }
        }
    }

    /** Rebuild network from serialized layer sizes + flat weight/bias tables. */
    public static SimpleMlp fromSerialized(int[] layerSizes, float[][][] weights, float[][] biases) {
        if (layerSizes == null || layerSizes.length < 2) {
            throw new IllegalArgumentException("bad layerSizes");
        }
        int[] hidden = new int[Math.max(0, layerSizes.length - 2)];
        if (hidden.length > 0) {
            System.arraycopy(layerSizes, 1, hidden, 0, hidden.length);
        }
        SimpleMlp net = new SimpleMlp(layerSizes[0], hidden, layerSizes[layerSizes.length - 1]);
        net.copyWeightsFrom(weights, biases);
        net.resetOptimizer();
        return net;
    }

    public int inputSize() {
        return inputSize;
    }

    public int outputSize() {
        return outputSize;
    }

    public int[] layerSizes() {
        return layerSizes.clone();
    }

    public int[] hiddenSizes() {
        if (layerSizes.length <= 2) {
            return new int[0];
        }
        int[] hidden = new int[layerSizes.length - 2];
        System.arraycopy(layerSizes, 1, hidden, 0, hidden.length);
        return hidden;
    }

    public float[][][] copyWeights() {
        float[][][] copy = new float[weights.length][][];
        for (int l = 0; l < weights.length; l++) {
            copy[l] = new float[weights[l].length][];
            for (int o = 0; o < weights[l].length; o++) {
                copy[l][o] = weights[l][o].clone();
            }
        }
        return copy;
    }

    public float[][] copyBiases() {
        float[][] copy = new float[biases.length][];
        for (int l = 0; l < biases.length; l++) {
            copy[l] = biases[l].clone();
        }
        return copy;
    }

    public void copyWeightsFrom(float[][][] srcW, float[][] srcB) {
        if (srcW == null || srcB == null || srcW.length != weights.length || srcB.length != biases.length) {
            throw new IllegalArgumentException("weight shape mismatch");
        }
        for (int l = 0; l < weights.length; l++) {
            if (srcW[l].length != weights[l].length || srcB[l].length != biases[l].length) {
                throw new IllegalArgumentException("layer " + l + " shape mismatch");
            }
            for (int o = 0; o < weights[l].length; o++) {
                if (srcW[l][o].length != weights[l][o].length) {
                    throw new IllegalArgumentException("row shape mismatch at " + l + "/" + o);
                }
                System.arraycopy(srcW[l][o], 0, weights[l][o], 0, weights[l][o].length);
            }
            System.arraycopy(srcB[l], 0, biases[l], 0, biases[l].length);
        }
    }

    public float[] forward(float[] input) {
        if (input.length != inputSize) {
            throw new IllegalArgumentException("expected input size " + inputSize);
        }
        float[] act = input;
        for (int l = 0; l < weights.length; l++) {
            float[] next = new float[weights[l].length];
            boolean last = l == weights.length - 1;
            for (int o = 0; o < next.length; o++) {
                float sum = biases[l][o];
                float[] row = weights[l][o];
                for (int i = 0; i < row.length; i++) {
                    sum += row[i] * act[i];
                }
                next[o] = last ? sum : relu(sum);
            }
            act = next;
        }
        return act;
    }

    public float trainSample(float[] input, float[] target, float learningRate) {
        int L = weights.length;
        float[][] activations = new float[L + 1][];
        activations[0] = input;

        for (int l = 0; l < L; l++) {
            float[] act = activations[l];
            float[] next = new float[weights[l].length];
            boolean last = l == L - 1;
            for (int o = 0; o < next.length; o++) {
                float sum = biases[l][o];
                float[] row = weights[l][o];
                for (int i = 0; i < row.length; i++) {
                    sum += row[i] * act[i];
                }
                next[o] = last ? sum : relu(sum);
            }
            activations[l + 1] = next;
        }

        float[] pred = activations[L];
        float mse = 0.0F;
        float[][] deltas = new float[L][];
        deltas[L - 1] = new float[outputSize];
        for (int o = 0; o < outputSize; o++) {
            float err = pred[o] - target[o];
            deltas[L - 1][o] = err;
            mse += err * err;
        }
        mse /= Math.max(1, outputSize);

        for (int l = L - 2; l >= 0; l--) {
            deltas[l] = new float[weights[l].length];
            for (int o = 0; o < weights[l].length; o++) {
                float sum = 0.0F;
                for (int n = 0; n < weights[l + 1].length; n++) {
                    sum += weights[l + 1][n][o] * deltas[l + 1][n];
                }
                deltas[l][o] = activations[l + 1][o] > 0.0F ? sum : 0.0F;
            }
        }

        adamStep++;
        float beta1 = 0.9F;
        float beta2 = 0.999F;
        float eps = 1.0E-8F;
        float corr1 = 1.0F - (float) Math.pow(beta1, adamStep);
        float corr2 = 1.0F - (float) Math.pow(beta2, adamStep);

        for (int l = 0; l < L; l++) {
            float[] act = activations[l];
            for (int o = 0; o < weights[l].length; o++) {
                float d = deltas[l][o];
                for (int i = 0; i < act.length; i++) {
                    float g = d * act[i];
                    mW[l][o][i] = beta1 * mW[l][o][i] + (1.0F - beta1) * g;
                    vW[l][o][i] = beta2 * vW[l][o][i] + (1.0F - beta2) * g * g;
                    float mHat = mW[l][o][i] / corr1;
                    float vHat = vW[l][o][i] / corr2;
                    weights[l][o][i] -= learningRate * mHat / (float) (Math.sqrt(vHat) + eps);
                }
                mB[l][o] = beta1 * mB[l][o] + (1.0F - beta1) * d;
                vB[l][o] = beta2 * vB[l][o] + (1.0F - beta2) * d * d;
                float mHatB = mB[l][o] / corr1;
                float vHatB = vB[l][o] / corr2;
                biases[l][o] -= learningRate * mHatB / (float) (Math.sqrt(vHatB) + eps);
            }
        }
        return mse;
    }

    public void resetOptimizer() {
        adamStep = 0;
        for (int l = 0; l < mW.length; l++) {
            for (int o = 0; o < mW[l].length; o++) {
                Arrays.fill(mW[l][o], 0.0F);
                Arrays.fill(vW[l][o], 0.0F);
            }
            Arrays.fill(mB[l], 0.0F);
            Arrays.fill(vB[l], 0.0F);
        }
    }

    private static float relu(float x) {
        return x > 0.0F ? x : 0.0F;
    }
}

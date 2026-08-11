package me.everyone.silentium.client.util.combat.steal;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Saves / loads stolen rotation MLP profiles under {@code Silentium/steal-rotations/}.
 */
@dev.raiska.j2c.NativeAnnotation
public final class RotationStealStorage {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String EXT = ".srot.json";

    private Path directory;

    public void initialize(Path directory) {
        this.directory = directory;
        try {
            Files.createDirectories(directory);
        } catch (IOException ignored) {
        }
    }

    public Path directory() {
        return directory;
    }

    public boolean isReady() {
        return directory != null;
    }

    public static String sanitizeName(String raw) {
        if (raw == null) {
            return "";
        }
        String cleaned = raw.replace("\"", "").trim();
        cleaned = cleaned.replaceAll("[\\\\/:*?\"<>|]", "_");
        cleaned = cleaned.replaceAll("\\s+", "_");
        if (cleaned.length() > 48) {
            cleaned = cleaned.substring(0, 48);
        }
        return cleaned;
    }

    public Path resolve(String name) {
        return directory.resolve(sanitizeName(name) + EXT);
    }

    public boolean exists(String name) {
        return directory != null && Files.isRegularFile(resolve(name));
    }

    public boolean save(StolenRotationProfile profile) throws IOException {
        if (directory == null || profile == null || profile.network() == null) {
            return false;
        }
        Files.createDirectories(directory);
        SimpleMlp net = profile.network();
        JsonObject root = new JsonObject();
        root.addProperty("version", StolenRotationProfile.FORMAT_VERSION);
        root.addProperty("name", profile.name());
        root.addProperty("stolenFrom", profile.stolenFrom());
        root.addProperty("createdAt", profile.createdAt());
        root.addProperty("sampleCount", profile.sampleCount());
        root.addProperty("onTargetSamples", profile.onTargetSamples());
        root.addProperty("offTargetSamples", profile.offTargetSamples());
        root.addProperty("finalLoss", profile.finalLoss());
        root.addProperty("inputSize", net.inputSize());
        root.addProperty("outputSize", net.outputSize());

        JsonArray hidden = new JsonArray();
        for (int h : net.hiddenSizes()) {
            hidden.add(h);
        }
        root.add("hidden", hidden);

        JsonArray layerSizes = new JsonArray();
        for (int s : net.layerSizes()) {
            layerSizes.add(s);
        }
        root.add("layerSizes", layerSizes);

        root.add("weights", weightsToJson(net.copyWeights()));
        root.add("biases", biasesToJson(net.copyBiases()));
        root.add("memoryBank", samplesToJson(profile.memoryBank()));

        Path path = resolve(profile.name());
        Files.writeString(path, GSON.toJson(root), StandardCharsets.UTF_8);
        return true;
    }

    public StolenRotationProfile load(String name) throws IOException {
        if (directory == null) {
            return null;
        }
        Path path = resolve(name);
        if (!Files.isRegularFile(path)) {
            return null;
        }
        String raw = Files.readString(path, StandardCharsets.UTF_8);
        JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
        int version = root.has("version") ? root.get("version").getAsInt() : 1;
        if (version > StolenRotationProfile.FORMAT_VERSION) {
            throw new IOException("unsupported steal profile version " + version);
        }

        int inputSize = root.get("inputSize").getAsInt();
        int outputSize = root.get("outputSize").getAsInt();
        int[] hidden;
        if (root.has("hidden")) {
            JsonArray arr = root.getAsJsonArray("hidden");
            hidden = new int[arr.size()];
            for (int i = 0; i < arr.size(); i++) {
                hidden[i] = arr.get(i).getAsInt();
            }
        } else {
            hidden = new int[]{32, 24};
        }

        if (inputSize != RotationSample.FEATURE_COUNT || outputSize != RotationSample.LABEL_COUNT) {
            throw new IOException(String.format(Locale.ROOT,
                "старый профиль %d→%d (нужен v5 full multipoint %d→%d). Пересними: .stealrotation \"nick\" \"name\"",
                inputSize, outputSize, RotationSample.FEATURE_COUNT, RotationSample.LABEL_COUNT));
        }

        float[][][] weights = weightsFromJson(root.getAsJsonArray("weights"));
        float[][] biases = biasesFromJson(root.getAsJsonArray("biases"));
        SimpleMlp net = new SimpleMlp(inputSize, hidden, outputSize);
        net.copyWeightsFrom(weights, biases);
        net.resetOptimizer();

        List<RotationSample> bank = root.has("memoryBank")
            ? samplesFromJson(root.getAsJsonArray("memoryBank"))
            : List.of();

        return new StolenRotationProfile(
            root.has("name") ? root.get("name").getAsString() : sanitizeName(name),
            root.has("stolenFrom") ? root.get("stolenFrom").getAsString() : "?",
            root.has("createdAt") ? root.get("createdAt").getAsLong() : 0L,
            root.has("sampleCount") ? root.get("sampleCount").getAsInt() : 0,
            root.has("onTargetSamples") ? root.get("onTargetSamples").getAsInt() : 0,
            root.has("offTargetSamples") ? root.get("offTargetSamples").getAsInt() : 0,
            root.has("finalLoss") ? root.get("finalLoss").getAsFloat() : 0.0F,
            net,
            bank
        );
    }

    public boolean delete(String name) throws IOException {
        if (directory == null) {
            return false;
        }
        Path path = resolve(name);
        return Files.deleteIfExists(path);
    }

    public List<String> listNames() {
        List<String> names = new ArrayList<>();
        if (directory == null || !Files.isDirectory(directory)) {
            return names;
        }
        try (Stream<Path> stream = Files.list(directory)) {
            stream.filter(p -> p.getFileName().toString().endsWith(EXT))
                .sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)))
                .forEach(p -> {
                    String file = p.getFileName().toString();
                    names.add(file.substring(0, file.length() - EXT.length()));
                });
        } catch (IOException ignored) {
        }
        return names;
    }

    private static JsonArray samplesToJson(List<RotationSample> samples) {
        JsonArray arr = new JsonArray();
        if (samples == null) {
            return arr;
        }
        for (RotationSample sample : samples) {
            JsonObject obj = new JsonObject();
            obj.add("f", floatArrayToJson(sample.features()));
            obj.add("l", floatArrayToJson(sample.labels()));
            arr.add(obj);
        }
        return arr;
    }

    private static List<RotationSample> samplesFromJson(JsonArray arr) {
        List<RotationSample> list = new ArrayList<>();
        if (arr == null) {
            return list;
        }
        for (int i = 0; i < arr.size(); i++) {
            JsonObject obj = arr.get(i).getAsJsonObject();
            float[] f = floatArrayFromJson(obj.getAsJsonArray("f"));
            float[] l = floatArrayFromJson(obj.getAsJsonArray("l"));
            if (f.length == RotationSample.FEATURE_COUNT && l.length == RotationSample.LABEL_COUNT) {
                list.add(new RotationSample(f, l));
            }
        }
        return list;
    }

    private static JsonArray floatArrayToJson(float[] values) {
        JsonArray arr = new JsonArray();
        for (float v : values) {
            arr.add(v);
        }
        return arr;
    }

    private static float[] floatArrayFromJson(JsonArray arr) {
        float[] out = new float[arr.size()];
        for (int i = 0; i < arr.size(); i++) {
            out[i] = arr.get(i).getAsFloat();
        }
        return out;
    }

    private static JsonArray weightsToJson(float[][][] weights) {
        JsonArray layers = new JsonArray();
        for (float[][] layer : weights) {
            JsonArray outs = new JsonArray();
            for (float[] row : layer) {
                JsonArray cells = new JsonArray();
                for (float v : row) {
                    cells.add(v);
                }
                outs.add(cells);
            }
            layers.add(outs);
        }
        return layers;
    }

    private static JsonArray biasesToJson(float[][] biases) {
        JsonArray layers = new JsonArray();
        for (float[] layer : biases) {
            JsonArray cells = new JsonArray();
            for (float v : layer) {
                cells.add(v);
            }
            layers.add(cells);
        }
        return layers;
    }

    private static float[][][] weightsFromJson(JsonArray layers) {
        float[][][] weights = new float[layers.size()][][];
        for (int l = 0; l < layers.size(); l++) {
            JsonArray outs = layers.get(l).getAsJsonArray();
            weights[l] = new float[outs.size()][];
            for (int o = 0; o < outs.size(); o++) {
                JsonArray row = outs.get(o).getAsJsonArray();
                weights[l][o] = new float[row.size()];
                for (int i = 0; i < row.size(); i++) {
                    weights[l][o][i] = row.get(i).getAsFloat();
                }
            }
        }
        return weights;
    }

    private static float[][] biasesFromJson(JsonArray layers) {
        float[][] biases = new float[layers.size()][];
        for (int l = 0; l < layers.size(); l++) {
            JsonArray row = layers.get(l).getAsJsonArray();
            biases[l] = new float[row.size()];
            for (int i = 0; i < row.size(); i++) {
                biases[l][i] = row.get(i).getAsFloat();
            }
        }
        return biases;
    }
}

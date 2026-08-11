package me.everyone.silentium.client.util.combat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class TremorManager {
    private final List<TremorFrame> frames = new ArrayList<>();
    private int currentFrame;

    public boolean loadFromAssets(String name) {
        frames.clear();
        currentFrame = 0;

        String path = "/assets/" + name + ".json";
        try (InputStream inputStream = TremorManager.class.getResourceAsStream(path)) {
            if (inputStream == null) {
                return false;
            }

            JsonArray array = JsonParser.parseReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8)).getAsJsonArray();
            for (JsonElement element : array) {
                JsonObject object = element.getAsJsonObject();
                frames.add(new TremorFrame(object.get("yaw").getAsFloat(), object.get("pitch").getAsFloat()));
            }
            return true;
        } catch (Exception ignored) {
            frames.clear();
            currentFrame = 0;
            return false;
        }
    }

    public TremorFrame nextFrame() {
        if (frames.isEmpty()) {
            return TremorFrame.EMPTY;
        }

        TremorFrame frame = frames.get(currentFrame);
        currentFrame = (currentFrame + 1) % frames.size();
        return frame;
    }

    public void reset() {
        currentFrame = 0;
    }

    public boolean isEmpty() {
        return frames.isEmpty();
    }

    public static final class TremorFrame {
        private static final TremorFrame EMPTY = new TremorFrame(0.0F, 0.0F);

        public final float yaw;
        public final float pitch;

        public TremorFrame(float yaw, float pitch) {
            this.yaw = yaw;
            this.pitch = pitch;
        }
    }
}

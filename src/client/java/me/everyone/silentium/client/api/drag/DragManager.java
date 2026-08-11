package me.everyone.silentium.client.api.drag;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.api.storage.StorageFile;
import me.everyone.silentium.client.api.storage.StoragePaths;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;

@dev.raiska.j2c.NativeAnnotation
public final class DragManager {
    private final Map<String, DragValue> values = new LinkedHashMap<>();
    private final Map<String, float[]> pending = new LinkedHashMap<>();
    private StorageFile file;
    private DragValue dragging;
    private float dragOffsetX;
    private float dragOffsetY;

    public void initialize(Path runDirectory) {
        file = new StorageFile(StoragePaths.dragsFile(runDirectory));
        file.migrateFrom(new StorageFile(StoragePaths.legacyDragsFile(runDirectory)));
        load();
    }

    public DragValue get(String id, float defaultX, float defaultY, float width, float height) {
        DragValue value = values.computeIfAbsent(id, key -> {
            float[] saved = pending.remove(key);
            return new DragValue(key, saved != null ? saved[0] : defaultX, saved != null ? saved[1] : defaultY);
        });
        value.setSize(width, height);
        value.setInteractable(true);
        return value;
    }


    public void beginFrame() {
        for (DragValue value : values.values()) {
            value.setInteractable(false);
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }

        boolean chatEditing = isEditing();
        DragValue best = null;
        float bestArea = Float.MAX_VALUE;

        for (DragValue value : values.values()) {
            if (!value.isInteractable()) {
                continue;
            }
            if (chatEditing && !value.getId().startsWith("hud_")) {
                continue;
            }
            if (value.getWidth() <= 1.0F || value.getHeight() <= 1.0F) {
                continue;
            }
            if (!value.contains(mouseX, mouseY)) {
                continue;
            }

            float area = value.getWidth() * value.getHeight();
            if (best == null || area <= bestArea) {
                best = value;
                bestArea = area;
            }
        }

        if (best == null) {
            return false;
        }

        dragging = best;
        dragOffsetX = (float) mouseX - best.getX();
        dragOffsetY = (float) mouseY - best.getY();
        return true;
    }

    public boolean mouseDragged(double mouseX, double mouseY) {
        if (dragging == null) {
            return false;
        }

        dragging.setPosition((float) mouseX - dragOffsetX, (float) mouseY - dragOffsetY);
        return true;
    }

    public void mouseReleased(int button) {
        if (button != 0 || dragging == null) {
            return;
        }

        save();
        SilentiumCore.getInstance().getConfigManager().requestAutoSave();
        dragging = null;
    }

    public boolean isEditing() {
        return MinecraftClient.getInstance().currentScreen instanceof ChatScreen;
    }

    public boolean isDragging() {
        return dragging != null;
    }

    public boolean isDragging(DragValue value) {
        return dragging == value;
    }

    public void renderOutline(DrawContext context, DragValue value, Theme theme) {
    }

    public List<String> exportLines() {
        List<String> lines = new ArrayList<>();
        for (DragValue value : values.values()) {
            lines.add(value.getId() + ":" + value.getX() + ":" + value.getY());
        }
        return lines;
    }

    public void importLines(List<String> lines) {
        pending.clear();
        for (String line : lines) {
            String[] parts = line.split(":");
            if (parts.length != 3) {
                continue;
            }

            try {
                pending.put(parts[0], new float[]{Float.parseFloat(parts[1]), Float.parseFloat(parts[2])});
            } catch (NumberFormatException ignored) {
            }
        }

        for (Map.Entry<String, float[]> entry : pending.entrySet()) {
            DragValue value = values.get(entry.getKey());
            if (value != null) {
                value.setPosition(entry.getValue()[0], entry.getValue()[1]);
            }
        }
    }

    private void load() {
        pending.clear();
        if (file == null) {
            return;
        }

        file.read().ifPresent(text -> {
            for (String line : text.split("\\R")) {
                String[] parts = line.split(":");
                if (parts.length != 3) {
                    continue;
                }

                try {
                    pending.put(parts[0], new float[]{Float.parseFloat(parts[1]), Float.parseFloat(parts[2])});
                } catch (NumberFormatException ignored) {
                }
            }
        });
    }

    private void save() {
        if (file == null) {
            return;
        }

        StringBuilder builder = new StringBuilder();
        for (String line : exportLines()) {
            builder.append(line).append('\n');
        }
        file.write(builder.toString());
    }

    @dev.raiska.j2c.NativeAnnotation
    public static final class DragValue {
        private final String id;
        private float x;
        private float y;
        private float width;
        private float height;
        private boolean interactable;

        private DragValue(String id, float x, float y) {
            this.id = id;
            this.x = x;
            this.y = y;
        }

        public String getId() {
            return id;
        }

        public float getX() {
            return x;
        }

        public float getY() {
            return y;
        }

        public float getWidth() {
            return width;
        }

        public float getHeight() {
            return height;
        }

        public void setSize(float width, float height) {
            this.width = width;
            this.height = height;
        }

        public void setPosition(float x, float y) {
            this.x = x;
            this.y = y;
        }

        public boolean isInteractable() {
            return interactable;
        }

        public void setInteractable(boolean interactable) {
            this.interactable = interactable;
        }

        public boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
        }
    }
}

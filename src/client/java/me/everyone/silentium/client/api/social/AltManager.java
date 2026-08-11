package me.everyone.silentium.client.api.social;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import me.everyone.silentium.client.api.storage.StorageFile;
import me.everyone.silentium.client.api.storage.StoragePaths;
import me.everyone.silentium.mixin.client.MinecraftClientAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.session.Session;
import net.minecraft.util.Uuids;

@dev.raiska.j2c.NativeAnnotation
public final class AltManager {
    private final Set<String> alts = new LinkedHashSet<>();
    private final Set<String> pinnedAlts = new LinkedHashSet<>();
    private StorageFile file;
    private StorageFile selectedFile;
    private StorageFile pinnedFile;
    private String selectedAlt;

    public void initialize(Path runDirectory) {
        file = new StorageFile(StoragePaths.altsFile(runDirectory), "Silentium-alts");
        file.migrateFrom(new StorageFile(StoragePaths.legacyAltsFile(runDirectory), "Silentium-alts"));
        selectedFile = new StorageFile(StoragePaths.selectedAltFile(runDirectory));
        pinnedFile = new StorageFile(StoragePaths.pinnedAltsFile(runDirectory));
        load();
        loadSelected();
        loadPinned();

        if (selectedAlt != null && alts.contains(selectedAlt)) {
            applySessionOnly(selectedAlt);
        }
    }

    public boolean add(String name) {
        String normalized = normalize(name);
        if (normalized == null) {
            return false;
        }

        boolean added = alts.add(normalized);
        if (added) {
            save();
        }
        return added;
    }

    public boolean remove(String name) {
        String normalized = normalize(name);
        if (normalized == null) {
            return false;
        }

        boolean removed = alts.remove(normalized);
        if (removed) {
            pinnedAlts.remove(normalized);
            save();
            savePinned();
        }
        return removed;
    }


    public List<String> getAlts() {
        List<String> result = new ArrayList<>(alts.size());
        for (String alt : alts) {
            if (pinnedAlts.contains(alt)) result.add(alt);
        }
        for (String alt : alts) {
            if (!pinnedAlts.contains(alt)) result.add(alt);
        }
        return List.copyOf(result);
    }

    public boolean isPinned(String name) {
        return name != null && pinnedAlts.contains(name);
    }

    public void togglePin(String name) {
        String normalized = normalize(name);
        if (normalized == null || !alts.contains(normalized)) return;
        if (pinnedAlts.contains(normalized)) {
            pinnedAlts.remove(normalized);
        } else {
            pinnedAlts.add(normalized);
        }
        savePinned();
    }

    public String getSelectedAlt() {
        return selectedAlt;
    }

    public void setSelectedAlt(String name) {
        this.selectedAlt = name;
        saveSelected();
    }

    public boolean switchTo(String name) {
        String normalized = normalize(name);
        if (normalized == null) {
            return false;
        }

        applySessionOnly(normalized);
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.getWindow() != null) {
            client.updateWindowTitle();
        }
        return true;
    }


    private void applySessionOnly(String normalized) {
        MinecraftClient client = MinecraftClient.getInstance();
        Session session = new Session(
            normalized,
            Uuids.getOfflinePlayerUuid(normalized),
            "",
            java.util.Optional.empty(),
            java.util.Optional.empty(),
            Session.AccountType.LEGACY
        );
        ((MinecraftClientAccessor) client).Silentium$setSession(session);
    }

    private void load() {
        alts.clear();
        if (file == null) {
            return;
        }

        Optional<String> text = file.read();
        if (text.isEmpty()) {
            return;
        }

        for (String line : text.get().split("\\R")) {
            String normalized = normalize(line);
            if (normalized != null) {
                alts.add(normalized);
            }
        }
    }

    private void loadSelected() {
        if (selectedFile == null) {
            return;
        }
        selectedFile.read()
            .map(String::trim)
            .filter(name -> !name.isEmpty())
            .ifPresent(name -> selectedAlt = name);
    }

    private void saveSelected() {
        if (selectedFile == null) {
            return;
        }
        if (selectedAlt != null && !selectedAlt.isEmpty()) {
            selectedFile.write(selectedAlt);
        } else {
            selectedFile.delete();
        }
    }

    private void save() {
        if (file == null) {
            return;
        }

        file.write(String.join("\n", alts));
    }

    private void loadPinned() {
        pinnedAlts.clear();
        if (pinnedFile == null) return;
        pinnedFile.read().ifPresent(text -> {
            for (String line : text.split("\\R")) {
                String normalized = normalize(line);
                if (normalized != null && alts.contains(normalized)) {
                    pinnedAlts.add(normalized);
                }
            }
        });
    }

    private void savePinned() {
        if (pinnedFile == null) return;
        if (pinnedAlts.isEmpty()) {
            pinnedFile.delete();
        } else {
            pinnedFile.write(String.join("\n", pinnedAlts));
        }
    }

    private String normalize(String name) {
        if (name == null) {
            return null;
        }

        String trimmed = name.trim();
        if (trimmed.length() < 3 || trimmed.length() > 16) {
            return null;
        }

        for (int i = 0; i < trimmed.length(); i++) {
            char character = trimmed.charAt(i);
            if ((character < 'a' || character > 'z')
                && (character < 'A' || character > 'Z')
                && (character < '0' || character > '9')
                && character != '_') {
                return null;
            }
        }

        return trimmed;
    }
}

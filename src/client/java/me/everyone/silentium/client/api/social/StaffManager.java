package me.everyone.silentium.client.api.social;

import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import me.everyone.silentium.client.api.storage.StorageFile;
import me.everyone.silentium.client.api.storage.StoragePaths;

@dev.raiska.j2c.NativeAnnotation
public final class StaffManager {
    private final Set<String> staff = new LinkedHashSet<>();
    private StorageFile file;

    public void initialize(Path runDirectory) {
        file = new StorageFile(StoragePaths.staffFile(runDirectory), "Silentium-staff");
        file.migrateFrom(new StorageFile(StoragePaths.legacyStaffFile(runDirectory), "Silentium-staff"));
        load();
    }

    public boolean add(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }

        boolean added = staff.add(normalize(name));
        if (added) {
            save();
        }
        return added;
    }

    public boolean remove(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }

        boolean removed = staff.remove(normalize(name));
        if (removed) {
            save();
        }
        return removed;
    }

    public void clear() {
        if (staff.isEmpty()) {
            return;
        }

        staff.clear();
        save();
    }

    public boolean isStaff(String name) {
        return name != null && staff.contains(normalize(name));
    }

    public Collection<String> getStaff() {
        return Set.copyOf(staff);
    }

    private String normalize(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }

    private void load() {
        staff.clear();
        if (file == null) {
            return;
        }

        Optional<String> text = file.read();
        if (text.isEmpty()) {
            return;
        }

        for (String line : text.get().split("\\R")) {
            if (!line.isBlank()) {
                staff.add(normalize(line));
            }
        }
    }

    private void save() {
        if (file == null) {
            return;
        }

        file.write(String.join("\n", staff));
    }
}

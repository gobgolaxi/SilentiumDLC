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
public final class FriendManager {
    private final Set<String> friends = new LinkedHashSet<>();
    private StorageFile file;

    public void initialize(Path runDirectory) {
        file = new StorageFile(StoragePaths.friendsFile(runDirectory), "Silentium-friends");
        file.migrateFrom(new StorageFile(StoragePaths.legacyFriendsFile(runDirectory), "Silentium-friends"));
        load();
    }

    public boolean add(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }

        boolean added = friends.add(normalize(name));
        if (added) {
            save();
        }
        return added;
    }

    public boolean remove(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }

        boolean removed = friends.remove(normalize(name));
        if (removed) {
            save();
        }
        return removed;
    }

    public boolean toggle(String name) {
        String normalized = normalize(name);
        if (friends.contains(normalized)) {
            friends.remove(normalized);
            save();
            return false;
        }

        friends.add(normalized);
        save();
        return true;
    }

    public void clear() {
        if (friends.isEmpty()) {
            return;
        }

        friends.clear();
        save();
    }

    public boolean isFriend(String name) {
        return name != null && friends.contains(normalize(name));
    }

    public Collection<String> getFriends() {
        return Set.copyOf(friends);
    }

    private String normalize(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }

    private void load() {
        friends.clear();
        if (file == null) {
            return;
        }

        Optional<String> text = file.read();
        if (text.isEmpty()) {
            return;
        }

        for (String line : text.get().split("\\R")) {
            if (!line.isBlank()) {
                friends.add(normalize(line));
            }
        }
    }

    private void save() {
        if (file == null) {
            return;
        }

        file.write(String.join("\n", friends));
    }
}

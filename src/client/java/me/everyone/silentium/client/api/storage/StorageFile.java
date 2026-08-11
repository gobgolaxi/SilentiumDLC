package me.everyone.silentium.client.api.storage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.util.Objects;
import java.util.Optional;
import me.everyone.silentium.client.SilentiumClient;
import me.everyone.silentium.client.util.io.StorageCipher;

public final class StorageFile {
    private final Path path;
    private final StorageCipher cipher;

    public StorageFile(Path path) {
        this(path, null);
    }

    public StorageFile(Path path, String cipherKey) {
        this.path = Objects.requireNonNull(path, "path");
        this.cipher = cipherKey == null || cipherKey.isBlank() ? null : new StorageCipher(cipherKey);
    }

    public Path getPath() {
        return path;
    }

    public boolean exists() {
        return Files.exists(path);
    }

    public Optional<String> read() {
        if (!exists()) {
            return Optional.empty();
        }

        try {
            String text = Files.readString(path, StandardCharsets.UTF_8);
            if (cipher == null) {
                return Optional.of(text);
            }
            return Optional.of(cipher.decrypt(text));
        } catch (IOException | GeneralSecurityException exception) {
            SilentiumClient.LOGGER.warn("Failed to read storage file {}", path, exception);
            return Optional.empty();
        }
    }

    public boolean write(String text) {
        try {
            Files.createDirectories(path.getParent());
            String output = cipher == null ? text : cipher.encrypt(text);
            Files.writeString(path, output, StandardCharsets.UTF_8);
            return true;
        } catch (IOException | GeneralSecurityException exception) {
            SilentiumClient.LOGGER.warn("Failed to write storage file {}", path, exception);
            return false;
        }
    }

    public boolean delete() {
        try {
            return Files.deleteIfExists(path);
        } catch (IOException exception) {
            SilentiumClient.LOGGER.warn("Failed to delete storage file {}", path, exception);
            return false;
        }
    }

    public boolean migrateFrom(StorageFile legacyFile) {
        if (legacyFile == null || exists() || !legacyFile.exists()) {
            return false;
        }

        Optional<String> legacyText = legacyFile.read();
        if (legacyText.isEmpty() || !write(legacyText.get())) {
            return false;
        }

        legacyFile.delete();
        return true;
    }

    public Path backup(String suffix) {
        String fileName = path.getFileName().toString();
        Path target = path.resolveSibling(fileName + suffix);
        try {
            Files.createDirectories(path.getParent());
            if (Files.exists(path)) {
                Files.copy(path, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            SilentiumClient.LOGGER.warn("Failed to backup storage file {}", path, exception);
        }
        return target;
    }
}

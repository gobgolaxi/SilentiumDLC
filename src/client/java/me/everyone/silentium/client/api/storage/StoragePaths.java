package me.everyone.silentium.client.api.storage;

import java.nio.file.Path;

@dev.raiska.j2c.NativeAnnotation
public final class StoragePaths {
    private static final String CLIENT_DIRECTORY = "Silentium";
    private static final String CONFIGS_DIRECTORY = "configs";
    private static final String STATE_DIRECTORY = "state";
    private static final String SOCIAL_DIRECTORY = "social";
    private static final String THEMES_DIRECTORY = "themes";
    private static final String STEAL_ROTATIONS_DIRECTORY = "steal-rotations";

    private StoragePaths() {
    }

    public static Path clientDirectory(Path runDirectory) {
        return runDirectory.resolve(CLIENT_DIRECTORY);
    }

    public static Path configsDirectory(Path runDirectory) {
        return clientDirectory(runDirectory).resolve(CONFIGS_DIRECTORY);
    }

    public static Path stateDirectory(Path runDirectory) {
        return clientDirectory(runDirectory).resolve(STATE_DIRECTORY);
    }

    public static Path socialDirectory(Path runDirectory) {
        return clientDirectory(runDirectory).resolve(SOCIAL_DIRECTORY);
    }

    public static Path themesDirectory(Path runDirectory) {
        return clientDirectory(runDirectory).resolve(THEMES_DIRECTORY);
    }

    public static Path stealRotationsDirectory(Path runDirectory) {
        return clientDirectory(runDirectory).resolve(STEAL_ROTATIONS_DIRECTORY);
    }

    public static Path dragsFile(Path runDirectory) {
        return stateDirectory(runDirectory).resolve("drags.txt");
    }

    public static Path legacyDragsFile(Path runDirectory) {
        return clientDirectory(runDirectory).resolve("drags.txt");
    }

    public static Path currentConfigFile(Path runDirectory) {
        return configsDirectory(runDirectory).resolve("current.txt");
    }

    public static Path legacyCurrentConfigFile(Path runDirectory) {
        return clientDirectory(runDirectory).resolve("current-config.txt");
    }

    public static Path friendsFile(Path runDirectory) {
        return socialDirectory(runDirectory).resolve("friends.txt");
    }

    public static Path legacyFriendsFile(Path runDirectory) {
        return clientDirectory(runDirectory).resolve("friends.txt");
    }

    public static Path staffFile(Path runDirectory) {
        return socialDirectory(runDirectory).resolve("staff.txt");
    }

    public static Path legacyStaffFile(Path runDirectory) {
        return clientDirectory(runDirectory).resolve("staff.txt");
    }

    public static Path altsFile(Path runDirectory) {
        return socialDirectory(runDirectory).resolve("alts.txt");
    }

    public static Path legacyAltsFile(Path runDirectory) {
        return clientDirectory(runDirectory).resolve("alts.txt");
    }

    public static Path selectedAltFile(Path runDirectory) {
        return socialDirectory(runDirectory).resolve("selected-alt.txt");
    }

    public static Path pinnedAltsFile(Path runDirectory) {
        return socialDirectory(runDirectory).resolve("pinned-alts.txt");
    }

    public static Path selectedThemeFile(Path runDirectory) {
        return themesDirectory(runDirectory).resolve("selected.txt");
    }

    public static Path legacySelectedThemeFile(Path runDirectory) {
        return clientDirectory(runDirectory).resolve("theme.txt");
    }

    public static Path customThemesFile(Path runDirectory) {
        return themesDirectory(runDirectory).resolve("custom.json");
    }

    public static Path legacyCustomThemesJsonFile(Path runDirectory) {
        return clientDirectory(runDirectory).resolve("themes.json");
    }

    public static Path legacyCustomThemesTextFile(Path runDirectory) {
        return clientDirectory(runDirectory).resolve("themes.txt");
    }
}

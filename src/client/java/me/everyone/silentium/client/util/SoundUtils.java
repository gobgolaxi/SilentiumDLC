package me.everyone.silentium.client.util;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.SilentiumClient;
import me.everyone.silentium.client.module.impl.misc.ClickGuiModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;

@dev.raiska.j2c.NativeAnnotation
public final class SoundUtils {
    private static float clientVolume = 0.7F;

    private SoundUtils() {
    }

    public static void play(RegistryEntry<SoundEvent> sound, float volume, float pitch) {
        if (!areSoundsEnabled()) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.getSoundManager() == null) {
            return;
        }

        float scaled = applyConfiguredVolume(volume);
        if (scaled <= 0.0001F) {
            return;
        }

        client.getSoundManager().play(PositionedSoundInstance.master(sound.value(), scaled, pitch));
    }

    public static void play(SoundEvent sound, float volume, float pitch) {
        if (!areSoundsEnabled()) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.getSoundManager() == null) {
            return;
        }

        float scaled = applyConfiguredVolume(volume);
        if (scaled <= 0.0001F) {
            return;
        }

        client.getSoundManager().play(PositionedSoundInstance.master(sound, scaled, pitch));
    }

    public static void playUiClick() {
        play(resolve("moduleon"), 0.55F, 1.18F);
    }

    public static void playUiClick(float pitch) {
        play(resolve("moduleon"), 0.55F, pitch);
    }

    public static void playSuccess() {
        play(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.65F, 1.15F);
    }

    public static void playMenuOpen() {
        play(resolve("menuopen"), 0.8F, 1.0F);
    }

    public static void playMenuClose() {
        play(resolve("menuclose"), 0.8F, 1.0F);
    }

    public static void playModuleToggle(boolean enabled) {
        play(resolve(enabled ? "moduleon" : "moduleoff"), 0.85F, enabled ? 1.0F : 0.98F);
    }

    public static void playConfigSaved() {
        play(resolve("cfgsave"), 0.75F, 1.0F);
    }

    public static void playConfigDeleted() {
        play(resolve("cfgdelete"), 0.75F, 1.0F);
    }

    public static void setClientVolume(float volume) {
        clientVolume = Math.max(0.0F, Math.min(1.0F, volume));
    }

    public static boolean areSoundsEnabled() {
        ClickGuiModule module = SilentiumCore.getInstance().getModuleManager()
            .getByClass(ClickGuiModule.class)
            .orElse(null);
        return module == null || module.isSoundsEnabled();
    }

    private static SoundEvent resolve(String soundName) {
        return SoundEvent.of(Identifier.of(SilentiumClient.MOD_ID, soundProfile() + "/" + soundName));
    }

    private static String soundProfile() {
        ClickGuiModule module = SilentiumCore.getInstance().getModuleManager().getByClass(ClickGuiModule.class).orElse(null);
        if (module == null) {
            return "creppy";
        }

        return "normal".equalsIgnoreCase(module.getSoundsMode()) ? "normal" : "creppy";
    }

    private static float applyConfiguredVolume(float volume) {
        return volume * resolveConfiguredVolume();
    }

    private static float resolveConfiguredVolume() {
        ClickGuiModule module = SilentiumCore.getInstance().getModuleManager().getByClass(ClickGuiModule.class).orElse(null);
        if (module != null) {
            // getSoundVolume already returns 0 when EnableSounds is off.
            clientVolume = Math.max(0.0F, Math.min(1.0F, module.getSoundVolume()));
        }
        return clientVolume;
    }
}

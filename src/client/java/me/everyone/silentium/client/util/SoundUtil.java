package me.everyone.silentium.client.util;

import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundEvent;

@dev.raiska.j2c.NativeAnnotation
public final class SoundUtil {
    private SoundUtil() {
    }

    public static void play(RegistryEntry<SoundEvent> sound, float volume, float pitch) {
        SoundUtils.play(sound, volume, pitch);
    }

    public static void play(SoundEvent sound, float volume, float pitch) {
        SoundUtils.play(sound, volume, pitch);
    }

    public static void playUiClick() {
        SoundUtils.playUiClick();
    }

    public static void playUiClick(float pitch) {
        SoundUtils.playUiClick(pitch);
    }

    public static void playSuccess() {
        SoundUtils.playSuccess();
    }

    public static void playConfigDeleted() {
        SoundUtils.playConfigDeleted();
    }
}

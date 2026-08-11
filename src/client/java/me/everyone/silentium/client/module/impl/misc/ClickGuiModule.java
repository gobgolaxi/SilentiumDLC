package me.everyone.silentium.client.module.impl.misc;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.gui.clickgui.ClickGuiScreen;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.util.SoundUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.glfw.GLFW;
import java.util.List;

@ModuleAdd(
    name = "ClickGui",
    description = "Opens the client menu",
    category = Category.MISC,
    bind = GLFW.GLFW_KEY_RIGHT_SHIFT
)
public final class ClickGuiModule extends Module {
    private final BooleanSetting enableSounds = addSetting(new BooleanSetting(
        "EnableSounds",
        "Play client UI sounds (menu, toggles, configs)",
        true
    ));
    private final NumberSetting volume = addSetting(new NumberSetting(
        "Volume",
        "Master volume for client UI sounds",
        70.0D,
        0.0D,
        100.0D,
        1.0D,
        enableSounds::getValue,
        value -> SoundUtils.setClientVolume(value.floatValue() / 100.0F)
    ));
    private final ModeSetting sounds = addSetting(new ModeSetting(
        "Sounds",
        "Selects the active client sound pack",
        "normal",
        List.of("creppy", "normal"),
        enableSounds::getValue
    ));

    public ClickGuiModule() {
        SoundUtils.setClientVolume(volume.getValue().floatValue() / 100.0F);
    }

    public boolean isSoundsEnabled() {
        return enableSounds.getValue();
    }

    public String getSoundsMode() {
        return sounds.getValue();
    }

    public float getSoundVolume() {
        if (!enableSounds.getValue()) {
            return 0.0F;
        }
        return volume.getValue().floatValue() / 100.0F;
    }

    @Override
    protected void onEnable() {
        MinecraftClient client = MinecraftClient.getInstance();
        client.execute(() -> {
            Screen current = client.currentScreen;
            if (current instanceof ClickGuiScreen) {
                current.close();
            } else {
                SilentiumCore.getInstance().openClickGui();
            }
        });
        setEnabled(false);
    }
}

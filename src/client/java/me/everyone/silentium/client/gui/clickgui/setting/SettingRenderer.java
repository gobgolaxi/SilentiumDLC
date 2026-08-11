package me.everyone.silentium.client.gui.clickgui.setting;

import me.everyone.silentium.client.module.setting.Setting;
import net.minecraft.client.gui.DrawContext;

public interface SettingRenderer<S extends Setting<?>> {
    void render(DrawContext context, S setting, String label, float px, float ry, float w,
                float ctrlW, float ctrlX, int mouseX, int mouseY, float a, float dt, ClickGuiPalette palette);

    boolean mouseClicked(S setting, double mouseX, double mouseY, int button,
                         float ctrlX, float ctrlW, float ry, float rowH, ClickGuiPalette palette);
}

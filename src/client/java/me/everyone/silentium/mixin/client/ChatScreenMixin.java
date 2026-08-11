package me.everyone.silentium.mixin.client;

import java.util.List;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.render.HudModule;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {
    @Shadow
    protected TextFieldWidget chatField;

    protected ChatScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void Silentium$applyCommandAutocomplete(int keyCode, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        if (keyCode != GLFW.GLFW_KEY_TAB || chatField == null) {
            return;
        }

        String text = chatField.getText();
        if (!text.startsWith(".")) {
            return;
        }

        List<String> suggestions = SilentiumCore.getInstance().getCommandManager().complete(text);
        if (suggestions.isEmpty()) {
            return;
        }

        chatField.setText(suggestions.getFirst() + " ");
        chatField.setCursorToEnd(false);
        cir.setReturnValue(true);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void Silentium$startDrag(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        // HUD element settings panel (RMB / LMB on toggles) while chat is open.
        HudModule hud = SilentiumCore.getInstance().getModuleManager()
            .getByClass(HudModule.class)
            .filter(HudModule::isEnabled)
            .orElse(null);
        if (hud != null) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                if (hud.handleElementRightClick(mouseX, mouseY)) {
                    cir.setReturnValue(true);
                    return;
                }
            }
            if (hud.handleSettingsClick(mouseX, mouseY, button)) {
                cir.setReturnValue(true);
                return;
            }
        }

        if (SilentiumCore.getInstance().getDragManager().mouseClicked(mouseX, mouseY, button)) {
            cir.setReturnValue(true);
        }
    }

    /** Leaving chat always dismisses HUD element settings (even mid-close animation). */
    @Inject(method = "removed", at = @At("HEAD"))
    private void Silentium$closeHudElementSettings(CallbackInfo ci) {
        SilentiumCore.getInstance().getModuleManager()
            .getByClass(HudModule.class)
            .ifPresent(hud -> {
                if (hud.settingsUi().isOpen()) {
                    hud.settingsUi().close();
                }
            });
    }

}

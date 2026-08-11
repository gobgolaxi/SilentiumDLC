package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import net.minecraft.client.gui.ParentElement;
import net.minecraft.client.gui.screen.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParentElement.class)
public interface ParentElementMixin {
    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void Silentium$dragInChat(double mouseX, double mouseY, int button, double deltaX, double deltaY, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ChatScreen && SilentiumCore.getInstance().getDragManager().mouseDragged(mouseX, mouseY)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"))
    private void Silentium$stopChatDrag(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ChatScreen) {
            SilentiumCore.getInstance().getDragManager().mouseReleased(button);
        }
    }
}

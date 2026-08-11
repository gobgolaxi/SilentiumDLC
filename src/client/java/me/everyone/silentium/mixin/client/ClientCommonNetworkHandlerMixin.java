package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.movement.AirStuckModule;
import me.everyone.silentium.client.module.impl.movement.ElytraMotionModule;
import me.everyone.silentium.client.module.impl.player.InventoryMoveModule;
import me.everyone.silentium.client.util.combat.CriticalHitManager;
import net.minecraft.client.network.ClientCommonNetworkHandler;
import net.minecraft.network.packet.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonNetworkHandler.class)
public abstract class ClientCommonNetworkHandlerMixin {
    /**
     * Buffer CLICK_WINDOW / CLOSE_WINDOW packets when InventoryMove is active
     * and the player is moving. The module flushes them after a non-moving
     * flying packet to avoid Grim MultiActionsC / MultiActionsD.
     */
    @Inject(
        method = "sendPacket(Lnet/minecraft/network/packet/Packet;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void Silentium$bufferInventoryPacket(Packet<?> packet, CallbackInfo ci) {
        if (InventoryMoveModule.tryBuffer(packet)) {
            ci.cancel();
        }
    }

    @ModifyVariable(
        method = "sendPacket(Lnet/minecraft/network/packet/Packet;)V",
        at = @At("HEAD"),
        argsOnly = true
    )
    private Packet<?> Silentium$replaceMovePacket(Packet<?> packet) {
        var rotationManager = SilentiumCore.getInstance().getRotationManager();
        // 1) Inject silent aim into the packet first.
        Packet<?> replaced = rotationManager.replacePacket(packet);

        // 2) Freeze modules: pin coords + strip AimDuplicateLook / keep BadPacketsE happy.
        ElytraMotionModule elytraMotion = SilentiumCore.getInstance().getModuleManager()
            .getByClass(ElytraMotionModule.class)
            .orElse(null);
        if (elytraMotion != null) {
            replaced = elytraMotion.rewriteOutgoingMovePacket(replaced);
        }
        AirStuckModule airStuck = SilentiumCore.getInstance().getModuleManager()
            .getByClass(AirStuckModule.class)
            .orElse(null);
        if (airStuck != null) {
            replaced = airStuck.rewriteOutgoingMovePacket(replaced);
        }

        rotationManager.observeOutgoing(replaced);
        CriticalHitManager.observeOutgoing(replaced);
        return replaced;
    }
}

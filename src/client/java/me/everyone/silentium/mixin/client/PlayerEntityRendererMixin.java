package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.render.NameTagsModule;
import me.everyone.silentium.client.render.invisible.PlayerInvisibleState;
import me.everyone.silentium.client.render.nametag.PlayerNameTagState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerEntityRendererMixin {
    @Unique private float Silentium$visualYaw;
    @Unique private float Silentium$visualPitch;
    @Unique private boolean Silentium$visualInit;

    @Inject(method = "updateRenderState(Lnet/minecraft/client/network/AbstractClientPlayerEntity;Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;F)V", at = @At("TAIL"))
    private void Silentium$captureNameTagState(AbstractClientPlayerEntity player, PlayerEntityRenderState state, float tickDelta, CallbackInfo ci) {
        PlayerNameTagState nameTagState = (PlayerNameTagState) state;
        nameTagState.Silentium$setHealth(player.getHealth() + player.getAbsorptionAmount());
        nameTagState.Silentium$setMaxHealth(player.getMaxHealth() + player.getAbsorptionAmount());

        ItemStack[] armorStacks = new ItemStack[4];
        int index = 0;
        for (ItemStack stack : player.getArmorItems()) {
            armorStacks[index++] = stack.copy();
            if (index >= armorStacks.length) {
                break;
            }
        }
        nameTagState.Silentium$setArmorStacks(armorStacks);
        nameTagState.Silentium$setMainHandStack(player.getMainHandStack().copy());
        nameTagState.Silentium$setOffHandStack(player.getOffHandStack().copy());
        nameTagState.Silentium$setBot(me.everyone.silentium.client.module.impl.combat.AntiBotModule.isBot(player));
        ((PlayerInvisibleState) state).Silentium$setInvisiblePlayer(player.isInvisible());

        // Hide vanilla name + scoreboard label while custom NameTags are active
        if (NameTagsModule.isActive()) {
            state.displayName = null;
            state.playerName = null;
        }

        // Local player in third person: make the body yaw, head and pitch of the rendered model follow
        // the silent aim. Done on the render state (not the entity) so it only affects the visual, never
        // the camera or the real rotation. renderYaw/renderPitch alone can't do pitch/body -- those come
        // from these state fields, which is why only the head yaw moved before.
        MinecraftClient client = MinecraftClient.getInstance();
        if (player == client.player
                && !client.options.getPerspective().isFirstPerson()
                && SilentiumCore.getInstance().getRotationManager().shouldApplyClientVisuals()) {
            float targetYaw = SilentiumCore.getInstance().getRotationManager().getYaw();
            float targetPitch = SilentiumCore.getInstance().getRotationManager().getPitch();
            if (!Silentium$visualInit) {
                Silentium$visualYaw = targetYaw;
                Silentium$visualPitch = targetPitch;
                Silentium$visualInit = true;
            }

            // Smooth the visual toward the aim, but only lightly — the old 1.1 deg/frame clamp combined
            // with the 0.4 lerp capped the model at ~0.44 deg per frame, so while the packet aim snapped
            // the rendered head/body crawled. Keep a per-frame clamp just to swallow post-attack
            // escape/orbit jitter, but set it high enough that real turns track the aim quickly.
            float yawDelta = MathHelper.wrapDegrees(targetYaw - Silentium$visualYaw);
            float pitchDelta = targetPitch - Silentium$visualPitch;
            float maxVisualDelta = 22.0F;
            yawDelta = MathHelper.clamp(yawDelta, -maxVisualDelta, maxVisualDelta);
            pitchDelta = MathHelper.clamp(pitchDelta, -maxVisualDelta * 0.7F, maxVisualDelta * 0.7F);

            Silentium$visualYaw += yawDelta * 0.55F;
            Silentium$visualPitch += pitchDelta * 0.55F;
            // Single source of truth for the local player's third-person visual: body + head + pitch all
            // driven from THIS smoother. yawDegrees is the head yaw relative to the body; 0 keeps the head
            // aligned with the body toward the aim, so it can't invert against a second smoother anymore.
            state.bodyYaw = Silentium$visualYaw;
            state.yawDegrees = 0.0F;
            state.pitch = Silentium$visualPitch;
        } else {
            Silentium$visualInit = false;
        }
    }

    @Inject(method = "renderLabelIfPresent(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;Lnet/minecraft/text/Text;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V", at = @At("HEAD"), cancellable = true)
    private void Silentium$cancelVanillaPlayerNameTag(PlayerEntityRenderState state, net.minecraft.text.Text text, net.minecraft.client.util.math.MatrixStack matrices, net.minecraft.client.render.VertexConsumerProvider consumers, int light, CallbackInfo ci) {
        if (NameTagsModule.isActive()) {
            ci.cancel();
        }
    }
}

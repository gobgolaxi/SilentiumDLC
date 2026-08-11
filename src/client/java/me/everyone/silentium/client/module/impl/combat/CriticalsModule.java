package me.everyone.silentium.client.module.impl.combat;

import java.util.concurrent.ThreadLocalRandom;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.AttackEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
/**
 * Packet criticals — port of Stich {@code PacketCriticals}.
 *
 * <p>Sends a micro up/down position pair before the attack so the server accepts
 * a critical hit while the player is in cobweb / under Slow Falling (or always
 * airborne in Grim mode). Skips while gliding.
 */
@ModuleAdd(
    name = "Criticals",
    description = "Packet criticals for web / slow falling (Stich PacketCriticals)",
    category = Category.COMBAT
)
public final class CriticalsModule extends Module {
    private final ModeSetting mode = addSetting(new ModeSetting(
        "Mode",
        "Packet crit algorithm",
        "ReallyWorld",
        java.util.List.of("ReallyWorld", "Grim")
    ));


    @EventHandler
    private void onAttack(AttackEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || player.networkHandler == null) {
            return;
        }
        if (player.isGliding()) {
            return;
        }

        boolean grim = "Grim".equals(mode.getValue());
        boolean inWeb = isInsideCobweb(client, player);
        boolean slowFalling = player.hasStatusEffect(StatusEffects.SLOW_FALLING);

        // ReallyWorld (Stich): only spoof inside web. Grim: any airborne non-integer Y.
        if (!grim && !inWeb && !slowFalling) {
            return;
        }
        if (player.isOnGround()) {
            return;
        }
        if (player.getY() == Math.floor(player.getY())) {
            return;
        }

        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        float offset = ThreadLocalRandom.current().nextFloat(1.0E-7F, 1.0E-6F);

        // Mini up/down pair — server sees a brief fall for crit validation.
        player.fallDistance = Math.max(player.fallDistance, 0.001F);
        player.networkHandler.sendPacket(
            new PlayerMoveC2SPacket.PositionAndOnGround(x, y + offset, z, false, false)
        );
        player.networkHandler.sendPacket(
            new PlayerMoveC2SPacket.PositionAndOnGround(x, y - offset, z, false, false)
        );
    }

    private static boolean isInsideCobweb(MinecraftClient client, ClientPlayerEntity player) {
        if (client.world == null) {
            return false;
        }

        return client.world.getBlockState(player.getBlockPos()).isOf(Blocks.COBWEB)
            || client.world.getBlockState(player.getBlockPos().up()).isOf(Blocks.COBWEB);
    }
}

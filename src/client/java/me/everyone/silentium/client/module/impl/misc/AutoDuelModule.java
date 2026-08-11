package me.everyone.silentium.client.module.impl.misc;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.module.setting.impl.StringSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.screen.slot.SlotActionType;

@dev.raiska.j2c.NativeAnnotation
@ModuleAdd(
    name = "AutoDuel",
    description = "Sends duel requests to random online players and auto-clicks the duel GUI",
    category = Category.MISC,
    bind = 0
)
public final class AutoDuelModule extends Module {

    private enum Phase {
        SEND_COMMAND,
        WAIT_GUI,
        CLICK_FIRST,
        CLICK_SECOND,
        COOLDOWN
    }

    private final NumberSetting frequency = addSetting(new NumberSetting(
            "Frequency", "Delay between full duel cycles, in ticks (20 ticks = 1s)",
            40, 5, 600, 1));

    private final NumberSetting guiTimeout = addSetting(new NumberSetting(
            "GUI Timeout", "Max ticks to wait for the duel GUI to open before retrying",
            60, 10, 200, 1));

    private final NumberSetting clickDelay = addSetting(new NumberSetting(
            "Click Delay", "Ticks to wait between the two slot clicks",
            4, 0, 40, 1));

    private final NumberSetting firstSlot = addSetting(new NumberSetting(
            "First Slot", "Slot index clicked first", 7, 0, 53, 1));

    private final NumberSetting secondSlot = addSetting(new NumberSetting(
            "Second Slot", "Slot index clicked second", 0, 0, 53, 1));

    private final StringSetting command = addSetting(new StringSetting(
            "Command", "Command sent (\"{nick}\" is replaced with the target)", "/duel {nick}"));

    private Phase phase = Phase.SEND_COMMAND;
    private int timer;
    private int waitTicks;


    @Override
    protected void onEnable() {
        phase = Phase.SEND_COMMAND;
        timer = 0;
        waitTicks = 0;
    }

    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.getNetworkHandler() == null) {
            return;
        }

        switch (phase) {
            case SEND_COMMAND -> {
                String cmd = buildCommand();
                if (cmd == null) {
                    timer = 0;
                    phase = Phase.COOLDOWN;
                    return;
                }
                client.player.networkHandler.sendChatCommand(stripLeadingSlash(cmd));
                System.out.println(cmd);
                waitTicks = 0;
                phase = Phase.WAIT_GUI;
            }
            case WAIT_GUI -> {
                waitTicks++;
                if (client.currentScreen instanceof HandledScreen) {
                    timer = 0;
                    phase = Phase.CLICK_FIRST;
                } else if (waitTicks >= guiTimeout.getValue()) {
                    timer = 0;
                    phase = Phase.COOLDOWN;
                }
            }
            case CLICK_FIRST -> {
                if (clickSlot(firstSlot.getValue().intValue())) {
                    timer = 0;
                    phase = Phase.CLICK_SECOND;
                } else {
                    timer = 0;
                    phase = Phase.COOLDOWN;
                }
            }
            case CLICK_SECOND -> {
                if (timer++ < clickDelay.getValue()) {
                    return;
                }
                clickSlot(secondSlot.getValue().intValue());
                timer = 0;
                phase = Phase.COOLDOWN;
            }
            case COOLDOWN -> {
                if (timer++ >= frequency.getValue()) {
                    timer = 0;
                    phase = Phase.SEND_COMMAND;
                }
            }
        }
    }

    private boolean clickSlot(int slot) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!(client.currentScreen instanceof HandledScreen<?> screen)) {
            return false;
        }
        if (slot < 0 || slot >= screen.getScreenHandler().slots.size()) {
            return false;
        }
        client.interactionManager.clickSlot(
                screen.getScreenHandler().syncId,
                slot,
                0,
                SlotActionType.PICKUP,
                client.player);
        return true;
    }

    private String buildCommand() {
        String nick = pickServerNick();
        if (nick == null) {
            return null;
        }
        return command.getValue().replace("{nick}", nick);
    }

    private String pickServerNick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.getNetworkHandler() == null || client.player == null) {
            return null;
        }

        String self = client.player.getGameProfile().getName();
        List<String> names = client.getNetworkHandler().getPlayerList().stream()
                .map(PlayerListEntry::getProfile)
                .map(GameProfile::getName)
                .filter(name -> name != null && !name.isBlank())
                .filter(name -> !name.equalsIgnoreCase(self))
                .toList();

        if (names.isEmpty()) {
            return null;
        }
        return names.get(ThreadLocalRandom.current().nextInt(names.size()));
    }

    private String stripLeadingSlash(String value) {
        return value.startsWith("/") ? value.substring(1) : value;
    }
}

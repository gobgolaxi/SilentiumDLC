package me.everyone.silentium.client.api.command;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import me.everyone.silentium.client.api.SilentiumCore;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

@dev.raiska.j2c.NativeAnnotation
public final class MacroManager {
    private final Map<Integer, String> macros = new LinkedHashMap<>();

    public boolean add(int bind, String command) {
        if (bind == GLFW.GLFW_KEY_UNKNOWN || command == null || command.isBlank()) {
            return false;
        }

        macros.put(bind, command.trim());
        return true;
    }

    public boolean remove(int bind) {
        return macros.remove(bind) != null;
    }

    public void clear() {
        macros.clear();
    }

    public String getCommand(int bind) {
        return macros.get(bind);
    }

    public List<MacroEntry> getEntries() {
        return macros.entrySet().stream()
            .map(entry -> new MacroEntry(entry.getKey(), entry.getValue()))
            .sorted(Comparator.comparingInt(MacroEntry::bind))
            .toList();
    }

    public void replaceAll(List<MacroEntry> entries) {
        macros.clear();
        if (entries == null) {
            return;
        }

        for (MacroEntry entry : entries) {
            if (entry == null || entry.bind() == GLFW.GLFW_KEY_UNKNOWN || entry.command() == null || entry.command().isBlank()) {
                continue;
            }
            macros.put(entry.bind(), entry.command().trim());
        }
    }

    public boolean trigger(int bind) {
        String command = macros.get(bind);
        if (command == null || command.isBlank()) {
            return false;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.getNetworkHandler() == null) {
            return false;
        }

        String trimmed = command.trim();
        if (trimmed.startsWith(CommandManager.PREFIX)) {
            SilentiumCore.getInstance().getCommandManager().executeClientCommand(trimmed);
            return true;
        }

        if (trimmed.startsWith("/")) {
            String chatCommand = trimmed.substring(1).trim();
            if (!chatCommand.isEmpty()) {
                client.getNetworkHandler().sendChatCommand(chatCommand);
                return true;
            }
            return false;
        }

        client.getNetworkHandler().sendChatMessage(trimmed);
        return true;
    }

    @dev.raiska.j2c.NativeAnnotation
    public record MacroEntry(int bind, String command) {
    }
}

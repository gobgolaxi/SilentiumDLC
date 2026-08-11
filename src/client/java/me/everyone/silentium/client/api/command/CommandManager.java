package me.everyone.silentium.client.api.command;

import java.awt.Color;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.BlockListProvider;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.api.fakeplayer.FakePlayerManager;
import me.everyone.silentium.client.module.impl.render.BlockEspModule;
import me.everyone.silentium.client.module.impl.player.NukerModule;
import me.everyone.silentium.client.module.setting.Setting;
import me.everyone.silentium.client.module.setting.impl.BindSetting;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.ColorSetting;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.module.setting.impl.StringSetting;
import me.everyone.silentium.client.module.setting.impl.ThemeSetting;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.util.input.BindCodes;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.registry.Registries;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

@dev.raiska.j2c.NativeAnnotation
public final class CommandManager {
    public static final String PREFIX = ".";

    private final Map<String, ClientCommand> commands = new LinkedHashMap<>();
    private final Map<String, Integer> keyMap = new LinkedHashMap<>();

    public void initialize() {
        buildKeyMap();
        registerDefaults();
        ClientSendMessageEvents.ALLOW_CHAT.register(this::handleChatMessage);
    }

    public List<String> complete(String rawInput) {
        if (rawInput == null) {
            return List.of();
        }

        String input = rawInput.startsWith(PREFIX) ? rawInput.substring(PREFIX.length()) : rawInput;
        if (input.isBlank()) {
            return commands.values().stream()
                .distinct()
                .map(command -> PREFIX + command.primaryName())
                .sorted(String::compareToIgnoreCase)
                .toList();
        }

        String trimmed = input.stripLeading();
        boolean endsWithSpace = trimmed.endsWith(" ");
        String[] split = trimmed.isBlank() ? new String[0] : trimmed.split("\\s+");
        if (split.length == 0) {
            return List.of();
        }

        if (split.length == 1 && !endsWithSpace) {
            String commandPrefix = split[0].toLowerCase(Locale.ROOT);
            return commands.values().stream()
                .distinct()
                .map(ClientCommand::primaryName)
                .filter(name -> name.startsWith(commandPrefix))
                .map(name -> PREFIX + name)
                .sorted(String::compareToIgnoreCase)
                .toList();
        }

        ClientCommand command = commands.get(split[0].toLowerCase(Locale.ROOT));
        if (command == null) {
            return List.of();
        }

        String[] args = Arrays.copyOfRange(split, 1, split.length);
        int argIndex = endsWithSpace ? args.length : Math.max(0, args.length - 1);
        String currentArg = endsWithSpace || args.length == 0 ? "" : args[args.length - 1];
        return command.complete(new CommandContext(args), argIndex, currentArg).stream()
            .map(suggestion -> buildSuggestion(command.primaryName(), args, argIndex, suggestion))
            .toList();
    }

    private boolean handleChatMessage(String message) {
        if (SilentiumCore.getInstance().isPanicActive()) {
            if ("67".equals(message.trim())) {
                SilentiumCore.getInstance().setPanicActive(false);
                send("Panic lock disabled");
                return false;
            }

            if (message.startsWith(PREFIX)) {
                return false;
            }
            return true;
        }

        if (!message.startsWith(PREFIX)) {
            return true;
        }

        execute(message.substring(PREFIX.length()).trim());
        return false;
    }

    public void executeClientCommand(String input) {
        if (input == null) {
            return;
        }

        String normalized = input.startsWith(PREFIX) ? input.substring(PREFIX.length()) : input;
        execute(normalized.trim());
    }

    private void execute(String input) {
        if (input.isBlank()) {
            send("Available commands: .help");
            return;
        }

        String[] split = input.split("\\s+");
        String name = split[0].toLowerCase(Locale.ROOT);
        String[] args = Arrays.copyOfRange(split, 1, split.length);
        ClientCommand command = commands.get(name);
        if (command == null) {
            send("Unknown command: " + name);
            return;
        }

        command.execute(new CommandContext(args));
    }

    private void registerDefaults() {
        register(new ClientCommand(
            List.of("help", "commands"),
            ".help",
            "Show all commands and short descriptions",
            context -> commands.values().stream()
                .distinct()
                .sorted((left, right) -> left.primaryName().compareToIgnoreCase(right.primaryName()))
                .forEach(command -> send(command.usage() + " - " + command.description()))
        ));

        register(new ClientCommand(
            List.of("friend", "f"),
            ".friend add/remove/list/clear <name>",
            "Manage the friend list",
            context -> {
                String action = context.arg(0, "");
                switch (action.toLowerCase(Locale.ROOT)) {
                    case "add" -> {
                        String name = context.arg(1, null);
                        if (name == null) {
                            send("Usage: .friend add <name>");
                            return;
                        }
                        boolean added = SilentiumCore.getInstance().getFriendManager().add(name);
                        send((added ? "Added friend: " : "Already friended: ") + name);
                    }
                    case "remove", "del", "delete" -> {
                        String name = context.arg(1, null);
                        if (name == null) {
                            send("Usage: .friend remove <name>");
                            return;
                        }
                        boolean removed = SilentiumCore.getInstance().getFriendManager().remove(name);
                        send((removed ? "Removed friend: " : "Friend not found: ") + name);
                    }
                    case "list" -> {
                        List<String> friends = new ArrayList<>(SilentiumCore.getInstance().getFriendManager().getFriends());
                        send(friends.isEmpty() ? "Friend list is empty" : "Friends: " + String.join(", ", friends));
                    }
                    case "clear" -> {
                        SilentiumCore.getInstance().getFriendManager().clear();
                        send("Friend list cleared");
                    }
                    default -> send("Usage: .friend add/remove/list/clear <name>");
                }
            },
            (context, argIndex, current) -> argIndex == 0 ? filter(List.of("add", "remove", "list", "clear"), current) : List.of()
        ));

        register(new ClientCommand(
            List.of("staff"),
            ".staff add/remove/list/clear <name>",
            "Manage the manual staff list",
            context -> {
                String action = context.arg(0, "");
                switch (action.toLowerCase(Locale.ROOT)) {
                    case "add" -> {
                        String name = context.arg(1, null);
                        if (name == null) {
                            send("Usage: .staff add <name>");
                            return;
                        }
                        boolean added = SilentiumCore.getInstance().getStaffManager().add(name);
                        send((added ? "Added staff: " : "Already in staff list: ") + name);
                    }
                    case "remove", "del", "delete" -> {
                        String name = context.arg(1, null);
                        if (name == null) {
                            send("Usage: .staff remove <name>");
                            return;
                        }
                        boolean removed = SilentiumCore.getInstance().getStaffManager().remove(name);
                        send((removed ? "Removed staff: " : "Staff not found: ") + name);
                    }
                    case "list" -> {
                        List<String> names = new ArrayList<>(SilentiumCore.getInstance().getStaffManager().getStaff());
                        send(names.isEmpty() ? "Staff list is empty" : "Staff: " + String.join(", ", names));
                    }
                    case "clear" -> {
                        SilentiumCore.getInstance().getStaffManager().clear();
                        send("Staff list cleared");
                    }
                    default -> send("Usage: .staff add/remove/list/clear <name>");
                }
            },
            (context, argIndex, current) -> {
                if (argIndex == 0) {
                    return filter(List.of("add", "remove", "list", "clear"), current);
                }
                if (argIndex == 1 && List.of("remove", "del", "delete").contains(context.arg(0, "").toLowerCase(Locale.ROOT))) {
                    return filter(SilentiumCore.getInstance().getStaffManager().getStaff(), current);
                }
                if (argIndex == 1 && "add".equalsIgnoreCase(context.arg(0, ""))) {
                    return filter(playerNames(), current);
                }
                return List.of();
            }
        ));

        register(new ClientCommand(
            List.of("macro"),
            ".macro add/remove/list <key> [command]",
            "Bind chat or client commands to keys",
            context -> {
                String action = context.arg(0, "");
                switch (action.toLowerCase(Locale.ROOT)) {
                    case "add" -> {
                        Integer key = parseKey(context.arg(1, null));
                        if (key == null || key == GLFW.GLFW_KEY_UNKNOWN) {
                            send("Usage: .macro add <key> <command>");
                            return;
                        }

                        if (context.argCount() < 3) {
                            send("Usage: .macro add <key> <command>");
                            return;
                        }

                        String command = String.join(" ", Arrays.copyOfRange(context.args(), 2, context.argCount())).trim();
                        boolean added = SilentiumCore.getInstance().getMacroManager().add(key, command);
                        if (!added) {
                            send("Failed to add macro");
                            return;
                        }

                        SilentiumCore.getInstance().getConfigManager().requestAutoSave();
                        send("Macro set: " + BindCodes.getName(key) + " -> " + command);
                    }
                    case "remove", "del", "delete" -> {
                        Integer key = parseKey(context.arg(1, null));
                        if (key == null || key == GLFW.GLFW_KEY_UNKNOWN) {
                            send("Usage: .macro remove <key>");
                            return;
                        }

                        boolean removed = SilentiumCore.getInstance().getMacroManager().remove(key);
                        if (!removed) {
                            send("Macro not found: " + BindCodes.getName(key));
                            return;
                        }

                        SilentiumCore.getInstance().getConfigManager().requestAutoSave();
                        send("Macro removed: " + BindCodes.getName(key));
                    }
                    case "list" -> {
                        List<String> entries = SilentiumCore.getInstance().getMacroManager().getEntries().stream()
                            .map(entry -> BindCodes.getName(entry.bind()) + "=" + entry.command())
                            .toList();
                        send(entries.isEmpty() ? "Macro list is empty" : "Macros: " + String.join(", ", entries));
                    }
                    default -> send("Usage: .macro add/remove/list <key> [command]");
                }
            },
            (context, argIndex, current) -> {
                if (argIndex == 0) {
                    return filter(List.of("add", "remove", "list"), current);
                }
                if (argIndex == 1 && List.of("add", "remove", "del", "delete").contains(context.arg(0, "").toLowerCase(Locale.ROOT))) {
                    return filter(keyMap.keySet(), current);
                }
                return List.of();
            }
        ));

        register(new ClientCommand(
            List.of("fakeplayer", "fp"),
            ".fakeplayer spawn/remove/toggle/status",
            "Spawn or remove a local fake player target",
            context -> {
                FakePlayerManager manager = SilentiumCore.getInstance().getFakePlayerManager();
                String action = context.arg(0, "toggle").toLowerCase(Locale.ROOT);
                switch (action) {
                    case "spawn", "add" -> send(manager.spawn()
                        ? "FakePlayer SIlentium spawned"
                        : "Failed to spawn FakePlayer: enter a world first");
                    case "remove", "despawn", "delete", "del" -> send(manager.remove()
                        ? "FakePlayer SIlentium removed"
                        : "FakePlayer is not spawned");
                    case "status" -> send(manager.isSpawned()
                        ? "FakePlayer SIlentium is spawned"
                        : "FakePlayer SIlentium is not spawned");
                    case "toggle" -> send(manager.isSpawned()
                        ? (manager.remove() ? "FakePlayer SIlentium removed" : "Failed to remove FakePlayer")
                        : (manager.spawn() ? "FakePlayer SIlentium spawned" : "Failed to spawn FakePlayer: enter a world first"));
                    default -> send("Usage: .fakeplayer spawn/remove/toggle/status");
                }
            },
            (context, argIndex, current) -> argIndex == 0 ? filter(List.of("spawn", "remove", "toggle", "status"), current) : List.of()
        ));

        register(new ClientCommand(
            List.of("module", "mod"),
            ".module list/toggle/enable/disable/favorite/settings/get/set <module> [setting] [value]",
            "Inspect modules, control them, and edit settings",
            context -> {
                String action = context.arg(0, "list").toLowerCase(Locale.ROOT);
                switch (action) {
                    case "list" -> {
                        String filter = context.arg(1, "");
                        List<Module> modules = SilentiumCore.getInstance().getModuleManager().getModules().stream()
                            .filter(module -> filter.isBlank()
                                || module.getName().toLowerCase(Locale.ROOT).contains(filter.toLowerCase(Locale.ROOT))
                                || module.getCategory().name().equalsIgnoreCase(filter))
                            .toList();
                        if (modules.isEmpty()) {
                            send("No modules matched");
                            return;
                        }
                        send("Modules: " + modules.stream().map(Module::getName).collect(Collectors.joining(", ")));
                    }
                    case "toggle" -> {
                        Module module = findModule(context.arg(1, null));
                        if (module == null) {
                            send("Module not found: " + context.arg(1, ""));
                            return;
                        }
                        module.toggle();
                        send(module.getName() + " is now " + (module.isEnabled() ? "enabled" : "disabled"));
                    }
                    case "enable", "on" -> {
                        Module module = findModule(context.arg(1, null));
                        if (module == null) {
                            send("Module not found: " + context.arg(1, ""));
                            return;
                        }
                        module.setEnabled(true);
                        send(module.getName() + " enabled");
                    }
                    case "disable", "off" -> {
                        Module module = findModule(context.arg(1, null));
                        if (module == null) {
                            send("Module not found: " + context.arg(1, ""));
                            return;
                        }
                        module.setEnabled(false);
                        send(module.getName() + " disabled");
                    }
                    case "favorite", "fav" -> {
                        Module module = findModule(context.arg(1, null));
                        if (module == null) {
                            send("Module not found: " + context.arg(1, ""));
                            return;
                        }
                        module.setFavorite(!module.isFavorite());
                        send(module.getName() + (module.isFavorite() ? " added to favorites" : " removed from favorites"));
                    }
                    case "settings" -> {
                        Module module = findModule(context.arg(1, null));
                        if (module == null) {
                            send("Module not found: " + context.arg(1, ""));
                            return;
                        }
                        List<String> settings = module.getSettings().stream()
                            .filter(Setting::isVisible)
                            .map(setting -> setting.getName() + "=" + formatSettingValue(setting))
                            .toList();
                        send(settings.isEmpty() ? module.getName() + " has no settings" : module.getName() + ": " + String.join(", ", settings));
                    }
                    case "get" -> {
                        Module module = findModule(context.arg(1, null));
                        Setting<?> setting = module == null ? null : findSetting(module, context.arg(2, null));
                        if (module == null || setting == null) {
                            send("Usage: .module get <module> <setting>");
                            return;
                        }
                        send(module.getName() + " " + setting.getName() + " = " + formatSettingValue(setting));
                    }
                    case "set" -> {
                        Module module = findModule(context.arg(1, null));
                        Setting<?> setting = module == null ? null : findSetting(module, context.arg(2, null));
                        if (module == null || setting == null || context.argCount() < 4) {
                            send("Usage: .module set <module> <setting> <value>");
                            return;
                        }
                        String value = String.join(" ", Arrays.copyOfRange(context.args(), 3, context.argCount()));
                        String result = setSettingValue(setting, value);
                        send(result == null
                            ? module.getName() + " " + setting.getName() + " set to " + formatSettingValue(setting)
                            : result);
                    }
                    default -> send("Usage: .module list/toggle/enable/disable/favorite/settings/get/set <module>");
                }
            },
            (context, argIndex, current) -> {
                if (argIndex == 0) {
                    return filter(List.of("list", "toggle", "enable", "disable", "favorite", "settings", "get", "set"), current);
                }
                if (argIndex == 1) {
                    String action = context.arg(0, "");
                    if ("list".equalsIgnoreCase(action)) {
                        List<String> values = new ArrayList<>();
                        for (Category category : Category.values()) {
                            values.add(category.name().toLowerCase(Locale.ROOT));
                        }
                        values.addAll(moduleNames());
                        return filter(values, current);
                    }
                    return filter(moduleNames(), current);
                }
                if (argIndex == 2 && List.of("get", "set").contains(context.arg(0, "").toLowerCase(Locale.ROOT))) {
                    Module module = findModule(context.arg(1, null));
                    return module == null ? List.of() : filter(module.getSettings().stream().map(Setting::getName).toList(), current);
                }
                if (argIndex == 3 && "set".equalsIgnoreCase(context.arg(0, ""))) {
                    Module module = findModule(context.arg(1, null));
                    Setting<?> setting = module == null ? null : findSetting(module, context.arg(2, null));
                    return completeSettingValue(setting, current);
                }
                return List.of();
            }
        ));

        register(new ClientCommand(
            List.of("toggle", "t"),
            ".toggle <module>",
            "Toggle a module quickly",
            context -> {
                Module module = findModule(context.arg(0, null));
                if (module == null) {
                    send("Module not found: " + context.arg(0, ""));
                    return;
                }
                module.toggle();
                send(module.getName() + " is now " + (module.isEnabled() ? "enabled" : "disabled"));
            },
            (context, argIndex, current) -> argIndex == 0 ? filter(moduleNames(), current) : List.of()
        ));

        register(new ClientCommand(
            List.of("bind"),
            ".bind <module> <key|none> | .bind list",
            "Assign binds or list current binds",
            context -> {
                if ("list".equalsIgnoreCase(context.arg(0, ""))) {
                    List<String> entries = SilentiumCore.getInstance().getModuleManager().getModules().stream()
                        .filter(module -> module.getBind() != GLFW.GLFW_KEY_UNKNOWN)
                        .map(module -> module.getName() + "=" + BindCodes.getName(module.getBind()))
                        .toList();
                    send(entries.isEmpty() ? "No module binds set" : "Binds: " + String.join(", ", entries));
                    return;
                }

                Module module = findModule(context.arg(0, null));
                if (module == null) {
                    send("Module not found: " + context.arg(0, ""));
                    return;
                }

                Integer key = parseKey(context.arg(1, null));
                if (key == null) {
                    send("Unknown key: " + context.arg(1, ""));
                    return;
                }

                module.setBind(key);
                send(module.getName() + " bind set to " + (key == GLFW.GLFW_KEY_UNKNOWN ? "none" : BindCodes.getName(key)));
            },
            (context, argIndex, current) -> {
                if (argIndex == 0) {
                    List<String> values = new ArrayList<>(moduleNames());
                    values.add("list");
                    return filter(values, current);
                }
                if (argIndex == 1) {
                    return filter(keyMap.keySet(), current);
                }
                return List.of();
            }
        ));

        register(new ClientCommand(
            List.of("theme"),
            ".theme <name>",
            "List or switch themes",
            context -> {
                if (context.argCount() == 0) {
                    List<String> themes = SilentiumCore.getInstance().getThemeManager().getThemes().stream().map(Theme::name).toList();
                    send("Themes: " + String.join(", ", themes));
                    return;
                }

                String themeName = String.join(" ", context.args());
                Theme theme = SilentiumCore.getInstance().getThemeManager().getTheme(themeName);
                if (theme == null) {
                    send("Theme not found: " + themeName);
                    return;
                }

                SilentiumCore.getInstance().getThemeManager().setCurrentTheme(theme.name());
                send("Theme set to " + theme.name());
            },
            (context, argIndex, current) -> argIndex == 0 ? filter(themeNames(), current) : List.of()
        ));

        register(new ClientCommand(
            List.of("config", "cfg"),
            ".config save/load/list/delete/current <name>",
            "Manage saved JSON configs",
            context -> {
                String action = context.arg(0, "").toLowerCase(Locale.ROOT);
                switch (action) {
                    case "save" -> {
                        String name = context.arg(1, SilentiumCore.getInstance().getConfigManager().getCurrentConfig());
                        boolean saved = SilentiumCore.getInstance().getConfigManager().save(name);
                        send(saved ? "Saved config: " + name : "Failed to save config: " + name);
                    }
                    case "load" -> {
                        String name = context.arg(1, SilentiumCore.getInstance().getConfigManager().getCurrentConfig());
                        boolean loaded = SilentiumCore.getInstance().getConfigManager().load(name);
                        send(loaded ? "Loaded config: " + name : "Failed to load config: " + name);
                    }
                    case "delete", "del" -> {
                        String name = context.arg(1, null);
                        if (name == null) {
                            send("Usage: .config delete <name>");
                            return;
                        }
                        boolean deleted = SilentiumCore.getInstance().getConfigManager().delete(name);
                        send(deleted ? "Deleted config: " + name : "Failed to delete config: " + name);
                    }
                    case "current" -> send("Current config: " + SilentiumCore.getInstance().getConfigManager().getCurrentConfig());
                    case "list" -> {
                        List<String> configs = SilentiumCore.getInstance().getConfigManager().list();
                        send(configs.isEmpty() ? "No saved configs" : "Configs: " + String.join(", ", configs));
                    }
                    default -> send("Usage: .config save/load/list/delete/current <name>");
                }
            },
            (context, argIndex, current) -> {
                if (argIndex == 0) {
                    return filter(List.of("save", "load", "list", "delete", "current"), current);
                }
                if (argIndex == 1) {
                    return filter(SilentiumCore.getInstance().getConfigManager().list(), current);
                }
                return List.of();
            }
        ));

        register(new ClientCommand(
            List.of("nuker", "nucker"),
            ".nuker addblock/removeblock/add/remove/list/clear <block_id>",
            "Manage Nuker block targets",
            context -> handleBlockListCommand(context, NukerModule.class, "Nuker", "addblock", "removeblock"),
            (context, argIndex, current) -> completeBlockListCommand(context, NukerModule.class, argIndex, current, "addblock", "removeblock")
        ));

        register(new ClientCommand(
            List.of("blockesp"),
            ".blockesp add/remove/list/clear <block_id>",
            "Manage BlockESP block targets",
            context -> handleBlockListCommand(context, BlockEspModule.class, "BlockESP", "add", "remove"),
            (context, argIndex, current) -> completeBlockListCommand(context, BlockEspModule.class, argIndex, current, "add", "remove")
        ));

        register(new ClientCommand(
            List.of("gps"),
            ".gps <x> <y> <z> | .gps clear",
            "Place or clear a world GPS marker",
            context -> {
                String action = context.arg(0, "");
                if (action.equalsIgnoreCase("clear") || action.equalsIgnoreCase("off") || action.equalsIgnoreCase("remove")) {
                    SilentiumCore.getInstance().getGpsManager().clear();
                    send("GPS marker cleared");
                    return;
                }

                if (context.argCount() == 0) {
                    send(SilentiumCore.getInstance().getGpsManager().describe());
                    return;
                }

                if (context.argCount() < 3) {
                    send("Usage: .gps <x> <y> <z> | .gps clear");
                    return;
                }

                Double x = parseCoordinate(context.arg(0, null));
                Double y = parseCoordinate(context.arg(1, null));
                Double z = parseCoordinate(context.arg(2, null));
                if (x == null || y == null || z == null) {
                    send("Coordinates must be numbers");
                    return;
                }

                SilentiumCore.getInstance().getGpsManager().set(x, y, z);
                send(String.format(Locale.ROOT, "GPS marker set to %.1f %.1f %.1f", x, y, z));
            },
            (context, argIndex, current) -> argIndex == 0 ? filter(List.of("clear", "off", "remove"), current) : List.of()
        ));

        register(new ClientCommand(
            List.of("panic"),
            ".panic",
            "Disable all currently enabled modules",
            context -> {
                MinecraftClient client = MinecraftClient.getInstance();
                SilentiumCore.getInstance().getModuleManager().disableAll();
                SilentiumCore.getInstance().setPanicActive(true);
                if (client.currentScreen != null) {
                    client.setScreen(null);
                }
                client.inGameHud.getChatHud().clear(false);
                send("Panic lock enabled. Type 67 in chat to unlock");
            }
        ));

        register(new ClientCommand(
            List.of("stealrotation", "stealrot", "srot"),
            ".stealrotation \"player\" \"profile\" | load/list/delete/status/stop/clear",
            "Steal a player's rotation into a named neural profile (saved under Silentium/steal-rotations)",
            context -> {
                var engine = SilentiumCore.getInstance().getRotationStealEngine();
                List<String> tokens = parseQuotedTokens(String.join(" ", context.args()));
                if (tokens.isEmpty()) {
                    send("Usage: .stealrotation \"player\" \"profileName\"");
                    send("       .stealrotation load \"profile\" | list | delete \"profile\" | status | stop | clear");
                    send("Stand near the player while they PvP. Aim + otvod samples train an MLP and save to disk.");
                    return;
                }

                String head = tokens.get(0).toLowerCase(Locale.ROOT);
                switch (head) {
                    case "status", "info" -> send(engine.describeStatus());
                    case "stop", "cancel" -> engine.stop();
                    case "clear", "reset" -> engine.clear();
                    case "list", "ls" -> {
                        List<String> names = engine.listProfiles();
                        send(names.isEmpty()
                            ? "No saved steal profiles (Silentium/steal-rotations)"
                            : "Steal profiles: " + String.join(", ", names));
                        if (engine.getActiveProfileName() != null) {
                            send("Active: " + engine.getActiveProfileName());
                        }
                    }
                    case "load" -> {
                        if (tokens.size() < 2) {
                            send("Usage: .stealrotation load \"profile\"");
                            return;
                        }
                        engine.loadProfile(tokens.get(1));
                    }
                    case "delete", "del", "remove" -> {
                        if (tokens.size() < 2) {
                            send("Usage: .stealrotation delete \"profile\"");
                            return;
                        }
                        engine.deleteProfile(tokens.get(1));
                    }
                    default -> {
                        // .stealrotation "player" "profile"
                        String nick = tokens.get(0);
                        String profile = tokens.size() >= 2
                            ? tokens.get(1)
                            : nick + "_rot";
                        if (tokens.size() > 2) {
                            // allow unquoted multi-word profile joined
                            profile = String.join("_", tokens.subList(1, tokens.size()));
                        }
                        if (engine.isBusy()) {
                            send("Already stealing from " + engine.getSourceName()
                                + " (" + String.format(Locale.ROOT, "%.0f%%", engine.getProgressPercent()) + "). "
                                + "Use .stealrotation stop first.");
                            return;
                        }
                        if (engine.startSteal(nick, profile)) {
                            send("Steal: " + nick + " → profile \"" + profile + "\". Progress in chat.");
                        } else {
                            send("Failed to start steal");
                        }
                    }
                }
            },
            (context, argIndex, current) -> {
                if (argIndex == 0) {
                    List<String> values = new ArrayList<>(playerNames());
                    values.add("status");
                    values.add("stop");
                    values.add("clear");
                    values.add("list");
                    values.add("load");
                    values.add("delete");
                    return filter(values, current);
                }
                if (argIndex == 1) {
                    String action = context.arg(0, "").toLowerCase(Locale.ROOT);
                    if (List.of("load", "delete", "del", "remove").contains(action)) {
                        return filter(SilentiumCore.getInstance().getRotationStealEngine().listProfiles(), current);
                    }
                }
                return List.of();
            }
        ));

    }

    private void register(ClientCommand command) {
        for (String alias : command.names()) {
            commands.put(alias.toLowerCase(Locale.ROOT), command);
        }
    }

    /** Split args supporting {@code "quoted names"} as single tokens. */
    private static List<String> parseQuotedTokens(String input) {
        List<String> out = new ArrayList<>();
        if (input == null || input.isBlank()) {
            return out;
        }
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
                continue;
            }
            if (!inQuotes && Character.isWhitespace(c)) {
                if (!cur.isEmpty()) {
                    out.add(cur.toString());
                    cur.setLength(0);
                }
                continue;
            }
            cur.append(c);
        }
        if (!cur.isEmpty()) {
            out.add(cur.toString());
        }
        return out;
    }

    private Module findModule(String name) {
        if (name == null) {
            return null;
        }
        return SilentiumCore.getInstance().getModuleManager().getByName(name).orElse(null);
    }

    private Setting<?> findSetting(Module module, String name) {
        if (module == null || name == null) {
            return null;
        }
        return module.getSettings().stream()
            .filter(setting -> setting.getName().equalsIgnoreCase(name))
            .findFirst()
            .orElse(null);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private String setSettingValue(Setting<?> setting, String rawValue) {
        try {
            if (setting instanceof BooleanSetting booleanSetting) {
                String normalized = rawValue.toLowerCase(Locale.ROOT);
                if (List.of("toggle", "switch").contains(normalized)) {
                    booleanSetting.toggle();
                    return null;
                }
                if (!List.of("true", "false", "on", "off", "yes", "no", "1", "0").contains(normalized)) {
                    return "Expected boolean: true/false/on/off/toggle";
                }
                ((Setting) setting).setValue(List.of("true", "on", "yes", "1").contains(normalized));
                return null;
            }

            if (setting instanceof NumberSetting) {
                ((Setting) setting).setValue(Double.parseDouble(rawValue));
                return null;
            }

            if (setting instanceof ModeSetting modeSetting) {
                String mode = modeSetting.getModes().stream()
                    .filter(value -> value.equalsIgnoreCase(rawValue))
                    .findFirst()
                    .orElse(null);
                if (mode == null) {
                    return "Available modes: " + String.join(", ", modeSetting.getModes());
                }
                ((Setting) setting).setValue(mode);
                return null;
            }

            if (setting instanceof StringSetting) {
                ((Setting) setting).setValue(rawValue);
                return null;
            }

            if (setting instanceof ThemeSetting themeSetting) {
                String theme = themeSetting.getThemes().stream()
                    .filter(value -> value.equalsIgnoreCase(rawValue))
                    .findFirst()
                    .orElse(null);
                if (theme == null) {
                    return "Available themes: " + String.join(", ", themeSetting.getThemes());
                }
                ((Setting) setting).setValue(theme);
                return null;
            }

            if (setting instanceof BindSetting) {
                Integer key = parseKey(rawValue);
                if (key == null) {
                    return "Unknown key: " + rawValue;
                }
                ((Setting) setting).setValue(key);
                return null;
            }

            if (setting instanceof ColorSetting) {
                ((Setting) setting).setValue(parseColor(rawValue));
                return null;
            }
        } catch (NumberFormatException exception) {
            return "Invalid number: " + rawValue;
        } catch (IllegalArgumentException exception) {
            return exception.getMessage();
        }
        return "Unsupported setting type: " + setting.getName();
    }

    private List<String> completeSettingValue(Setting<?> setting, String current) {
        if (setting instanceof BooleanSetting) {
            return filter(List.of("true", "false", "toggle"), current);
        }
        if (setting instanceof ModeSetting modeSetting) {
            return filter(modeSetting.getModes(), current);
        }
        if (setting instanceof ThemeSetting themeSetting) {
            return filter(themeSetting.getThemes(), current);
        }
        if (setting instanceof BindSetting) {
            return filter(keyMap.keySet(), current);
        }
        return List.of();
    }

    private String formatSettingValue(Setting<?> setting) {
        if (setting instanceof NumberSetting numberSetting) {
            return String.format(Locale.ROOT, "%.2f", numberSetting.getValue());
        }
        if (setting instanceof BindSetting bindSetting) {
            return BindCodes.getName(bindSetting.getValue());
        }
        if (setting instanceof ColorSetting colorSetting) {
            return String.format(Locale.ROOT, "#%08X", colorSetting.getRgb());
        }
        return String.valueOf(setting.getValue());
    }

    private Color parseColor(String value) {
        String normalized = value.trim();
        if (normalized.startsWith("#")) {
            normalized = normalized.substring(1);
        }
        if (normalized.length() == 6) {
            normalized = "FF" + normalized;
        }
        if (normalized.length() != 8) {
            throw new IllegalArgumentException("Expected color: #RRGGBB or #AARRGGBB");
        }
        return new Color((int) Long.parseLong(normalized, 16), true);
    }

    private Integer parseKey(String keyName) {
        if (keyName == null) {
            return null;
        }

        String normalized = keyName.toLowerCase(Locale.ROOT);
        if (normalized.equals("none") || normalized.equals("unbind")) {
            return GLFW.GLFW_KEY_UNKNOWN;
        }

        if (normalized.equals("wheelup")) {
            return BindCodes.MOUSE_WHEEL_UP;
        }
        if (normalized.equals("wheeldown")) {
            return BindCodes.MOUSE_WHEEL_DOWN;
        }

        return keyMap.get(normalized);
    }

    private int parsePort(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int value = Integer.parseInt(raw);
            return value < 1 || value > 65535 ? fallback : value;
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private Double parseCoordinate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Double.parseDouble(raw);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private void handleBlockListCommand(CommandContext context, Class<? extends Module> moduleClass, String moduleName, String addAlias, String removeAlias) {
        BlockListProvider provider = getBlockListProvider(moduleClass);
        if (provider == null) {
            send(moduleName + " module not found");
            return;
        }

        String action = context.arg(0, "").toLowerCase(Locale.ROOT);
        switch (action) {
            case "add", "addblock" -> {
                Identifier id = parseBlockId(context.arg(1, null));
                if (id == null) {
                    send("Usage: ." + moduleName.toLowerCase(Locale.ROOT) + " " + addAlias + " <minecraft:block>");
                    return;
                }
                boolean added = provider.addTrackedBlock(id);
                send((added ? "Added " : "Already added ") + id + " to " + moduleName);
            }
            case "remove", "removeblock", "del", "delete" -> {
                Identifier id = parseBlockId(context.arg(1, null));
                if (id == null) {
                    send("Usage: ." + moduleName.toLowerCase(Locale.ROOT) + " " + removeAlias + " <minecraft:block>");
                    return;
                }
                boolean removed = provider.removeTrackedBlock(id);
                send((removed ? "Removed " : "Block not found in list: ") + id + (removed ? " from " + moduleName : ""));
            }
            case "list" -> {
                List<String> blocks = provider.getTrackedBlocks().stream().map(Identifier::toString).toList();
                send(blocks.isEmpty() ? moduleName + " list is empty" : moduleName + " blocks: " + String.join(", ", blocks));
            }
            case "clear" -> {
                provider.clearTrackedBlocks();
                send(moduleName + " block list cleared");
            }
            default -> send("Usage: ." + moduleName.toLowerCase(Locale.ROOT) + " " + addAlias + "/" + removeAlias + "/list/clear <block_id>");
        }
    }

    private List<String> completeBlockListCommand(CommandContext context, Class<? extends Module> moduleClass, int argIndex, String current, String addAlias, String removeAlias) {
        if (argIndex == 0) {
            return filter(List.of(addAlias, removeAlias, "add", "remove", "list", "clear"), current);
        }
        if (argIndex != 1) {
            return List.of();
        }

        String action = context.arg(0, "").toLowerCase(Locale.ROOT);
        if (List.of("remove", "removeblock", "del", "delete").contains(action)) {
            BlockListProvider provider = getBlockListProvider(moduleClass);
            if (provider == null) {
                return List.of();
            }
            return filter(provider.getTrackedBlocks().stream().map(Identifier::toString).toList(), current);
        }

        if (List.of("add", "addblock").contains(action)) {
            return filter(Registries.BLOCK.getIds().stream().map(Identifier::toString).toList(), current);
        }

        return List.of();
    }

    private BlockListProvider getBlockListProvider(Class<? extends Module> moduleClass) {
        Module module = SilentiumCore.getInstance().getModuleManager().getByClass(moduleClass).orElse(null);
        return module instanceof BlockListProvider provider ? provider : null;
    }

    private Identifier parseBlockId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }

        Identifier id = Identifier.tryParse(raw.toLowerCase(Locale.ROOT));
        if (id == null || !Registries.BLOCK.containsId(id)) {
            return null;
        }
        return id;
    }

    private void buildKeyMap() {
        keyMap.clear();
        for (Field field : GLFW.class.getFields()) {
            if (!field.getName().startsWith("GLFW_KEY_")) {
                continue;
            }

            try {
                int value = field.getInt(null);
                String name = field.getName().substring("GLFW_KEY_".length()).toLowerCase(Locale.ROOT);
                keyMap.put(name, value);
                keyMap.put(name.replace("_", ""), value);
            } catch (IllegalAccessException ignored) {
            }
        }

        keyMap.put("none", GLFW.GLFW_KEY_UNKNOWN);
        keyMap.put("mouse1", BindCodes.MOUSE_LEFT);
        keyMap.put("mouse2", BindCodes.MOUSE_RIGHT);
        keyMap.put("mouse3", BindCodes.MOUSE_MIDDLE);
        keyMap.put("mouse4", BindCodes.MOUSE_4);
        keyMap.put("mouse5", BindCodes.MOUSE_5);
        keyMap.put("m4", BindCodes.MOUSE_4);
        keyMap.put("m5", BindCodes.MOUSE_5);
        keyMap.put("wheelup", BindCodes.MOUSE_WHEEL_UP);
        keyMap.put("wheeldown", BindCodes.MOUSE_WHEEL_DOWN);
        keyMap.put("rshift", GLFW.GLFW_KEY_RIGHT_SHIFT);
        keyMap.put("lshift", GLFW.GLFW_KEY_LEFT_SHIFT);
        keyMap.put("rctrl", GLFW.GLFW_KEY_RIGHT_CONTROL);
        keyMap.put("lctrl", GLFW.GLFW_KEY_LEFT_CONTROL);
        keyMap.put("ctrl", GLFW.GLFW_KEY_LEFT_CONTROL);
        keyMap.put("shift", GLFW.GLFW_KEY_LEFT_SHIFT);
    }

    private List<String> moduleNames() {
        return SilentiumCore.getInstance().getModuleManager().getModules().stream().map(Module::getName).toList();
    }

    private List<String> themeNames() {
        return SilentiumCore.getInstance().getThemeManager().getThemes().stream().map(Theme::name).toList();
    }

    private List<String> playerNames() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.getNetworkHandler() == null) {
            return List.of();
        }

        return client.getNetworkHandler().getListedPlayerListEntries().stream()
            .map(PlayerListEntry::getProfile)
            .map(profile -> profile.getName())
            .filter(Objects::nonNull)
            .toList();
    }

    private List<String> filter(Collection<String> values, String current) {
        String lower = current.toLowerCase(Locale.ROOT);
        return values.stream()
            .filter(Objects::nonNull)
            .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(lower))
            .distinct()
            .sorted(String::compareToIgnoreCase)
            .toList();
    }

    private String buildSuggestion(String commandName, String[] args, int replaceIndex, String suggestion) {
        List<String> parts = new ArrayList<>();
        parts.add(commandName);
        for (int i = 0; i < replaceIndex && i < args.length; i++) {
            parts.add(args[i]);
        }
        parts.add(suggestion);
        return PREFIX + String.join(" ", parts);
    }

    private void send(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        Text text = themedMessage(message);
        if (client.player != null) {
            client.player.sendMessage(text, false);
            return;
        }

        client.inGameHud.getChatHud().addMessage(text);
    }

    private Text themedMessage(String message) {
        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        MutableText text = Text.empty();
        String prefix = "[Silentium]";
        for (int i = 0; i < prefix.length(); i++) {
            float progress = prefix.length() <= 1 ? 0.0F : (float) i / (float) (prefix.length() - 1);
            int color = blend(theme.accent(), theme.accentSecondary(), progress);
            text.append(Text.literal(String.valueOf(prefix.charAt(i))).styled(style -> style.withColor(TextColor.fromRgb(color & 0x00FFFFFF))));
        }
        text.append(Text.literal(" " + message).styled(style -> style.withColor(TextColor.fromRgb(0xFFFFFF))));
        return text;
    }

    private int blend(int left, int right, float progress) {
        float clamped = Math.max(0.0F, Math.min(1.0F, progress));
        int r = (int) (((left >> 16) & 0xFF) + (((right >> 16) & 0xFF) - ((left >> 16) & 0xFF)) * clamped);
        int g = (int) (((left >> 8) & 0xFF) + (((right >> 8) & 0xFF) - ((left >> 8) & 0xFF)) * clamped);
        int b = (int) ((left & 0xFF) + ((right & 0xFF) - (left & 0xFF)) * clamped);
        return r << 16 | g << 8 | b;
    }

    @dev.raiska.j2c.NativeAnnotation
    private record ClientCommand(
        List<String> names,
        String usage,
        String description,
        CommandExecutor executor,
        CommandCompleter completer
    ) {
        private ClientCommand(List<String> names, String usage, String description, CommandExecutor executor) {
            this(names, usage, description, executor, (context, argIndex, current) -> List.of());
        }

        private String primaryName() {
            return names.getFirst();
        }

        private void execute(CommandContext context) {
            executor.execute(context);
        }

        private List<String> complete(CommandContext context, int argIndex, String currentArg) {
            return completer.complete(context, argIndex, currentArg);
        }
    }

    @FunctionalInterface
    private interface CommandExecutor {
        void execute(CommandContext context);
    }

    @FunctionalInterface
    private interface CommandCompleter {
        List<String> complete(CommandContext context, int argIndex, String currentArg);
    }

    @dev.raiska.j2c.NativeAnnotation
    public static final class CommandContext {
        private final String[] args;

        private CommandContext(String[] args) {
            this.args = args;
        }

        public String arg(int index, String fallback) {
            return index >= 0 && index < args.length ? args[index] : fallback;
        }

        public String[] args() {
            return args;
        }

        public int argCount() {
            return args.length;
        }
    }
}

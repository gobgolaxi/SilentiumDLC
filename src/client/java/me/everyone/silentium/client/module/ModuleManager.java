package me.everyone.silentium.client.module;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventBus;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.EventPriority;
import me.everyone.silentium.client.api.event.events.KeyEvent;
import me.everyone.silentium.client.gui.clickgui.ClickGuiScreen;
import me.everyone.silentium.client.module.impl.misc.ClickGuiModule;
import me.everyone.silentium.client.module.impl.render.NotificationsModule;
import me.everyone.silentium.client.api.notification.NotificationType;
import me.everyone.silentium.client.util.SoundUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

public final class ModuleManager {
    private final EventBus eventBus;
    private final List<Module> modules = new ArrayList<>();
    private final Set<Integer> pressedKeys = new HashSet<>();
    private boolean suppressNotifications;
    private int suppressFeedbackDepth;

    public ModuleManager(EventBus eventBus) {
        this.eventBus = eventBus;
    }

    public void register(Module module) {
        module.collectSettings();
        module.attach(this);
        modules.add(module);
        modules.sort(Comparator
            .comparingInt(Module::getPriority)
            .thenComparing(Module::getName, String.CASE_INSENSITIVE_ORDER));
    }

    public void enableDefaultModules() {
        suppressNotifications = true;
        beginBulkUpdate();
        for (Module module : modules) {
            if (module.isDefaultEnabled()) {
                setEnabled(module, true);
            }
        }
        endBulkUpdate();
        suppressNotifications = false;
    }

    public void toggle(Module module) {
        setEnabled(module, !module.isEnabled());
    }

    public void beginBulkUpdate() {
        suppressFeedbackDepth++;
    }

    public void endBulkUpdate() {
        if (suppressFeedbackDepth > 0) {
            suppressFeedbackDepth--;
        }
    }

    public void triggerBind(int bind) {
        if (SilentiumCore.getInstance().isPanicActive()) {
            return;
        }

        for (Module module : modules) {
            if (module.getBind() == bind) {
                toggle(module);
            }
        }

        SilentiumCore.getInstance().getMacroManager().trigger(bind);
    }

    public void setEnabled(Module module, boolean enabled) {
        if (module.isEnabled() == enabled) {
            return;
        }

        boolean persistToggle = !(module instanceof ClickGuiModule);
        boolean emitFeedback = suppressFeedbackDepth == 0;

        module.markEnabled(enabled);

        if (enabled) {
            eventBus.register(module);
            module.onEnable();
            if (persistToggle && emitFeedback) {
                SoundUtils.playModuleToggle(true);
            }
            if (persistToggle) {
                SilentiumCore.getInstance().getConfigManager().requestAutoSave();
            }
            notifyToggle(module, true);
            return;
        }

        module.onDisable();
        eventBus.unregister(module);
        if (persistToggle && emitFeedback) {
            SoundUtils.playModuleToggle(false);
        }
        if (persistToggle) {
            SilentiumCore.getInstance().getConfigManager().requestAutoSave();
        }
        notifyToggle(module, false);
    }

    public List<Module> getModules() {
        return List.copyOf(modules);
    }

    public List<Module> getModules(Category category) {
        return modules.stream().filter(module -> module.getCategory() == category).toList();
    }

    public List<Module> getFavoriteModules() {
        return modules.stream().filter(Module::isFavorite).toList();
    }

    public Optional<Module> getByName(String name) {
        return modules.stream().filter(module -> module.getName().equalsIgnoreCase(name)).findFirst();
    }

    public <T extends Module> Optional<T> getByClass(Class<T> moduleClass) {
        return modules.stream()
            .filter(moduleClass::isInstance)
            .map(moduleClass::cast)
            .findFirst();
    }

    public void disableAll() {
        for (Module module : modules) {
            if (module.isEnabled()) {
                setEnabled(module, false);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    private void onKey(KeyEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (event.isRelease()) {
            pressedKeys.remove(event.getKey());
            return;
        }

        if (SilentiumCore.getInstance().isPanicActive()) {
            return;
        }

        // Ignore key-repeat; only real presses toggle modules.
        if (!event.isPress() || !pressedKeys.add(event.getKey())) {
            return;
        }

        // While a menu is open, block module binds — except ClickGui so the same
        // key can close the menu.
        if (client.currentScreen != null) {
            if (isClickGuiScreen(client.currentScreen)) {
                getByClass(ClickGuiModule.class).ifPresent(clickGui -> {
                    if (clickGui.getBind() == event.getKey()) {
                        toggle(clickGui);
                    }
                });
            }
            return;
        }

        triggerBind(event.getKey());
    }

    private static boolean isClickGuiScreen(Screen screen) {
        return screen instanceof ClickGuiScreen;
    }

    private void notifyToggle(Module module, boolean enabled) {
        if (module instanceof NotificationsModule || suppressNotifications) {
            return;
        }
        boolean show = getByClass(NotificationsModule.class)
            .map(n -> n.isEnabled() && n.moduleToggles())
            .orElse(false);
        if (!show) {
            return;
        }
        var lang = SilentiumCore.getInstance().getLanguageManager();
        SilentiumCore.getInstance().getNotificationManager().publish(
            lang.tr("common.module"),
            module.getDisplayName() + " " + (enabled ? lang.tr("common.enabled") : lang.tr("common.disabled")),
            enabled ? NotificationType.SUCCESS : NotificationType.INFO
        );
    }
}

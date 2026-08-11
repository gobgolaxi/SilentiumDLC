package me.everyone.silentium.client.module;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.setting.Setting;

/**
 * Base class for all client modules.
 * Metadata comes from {@link ModuleAdd} on the concrete class (no {@code super(...)} needed).
 * {@link Setting} instance fields are collected automatically on register.
 */
@Getter
public abstract class Module {
    private final String name;
    private final String description;
    private final Category category;
    private final boolean defaultEnabled;
    private final int priority;

    @Getter(AccessLevel.NONE)
    private final List<Setting<?>> settings = new ArrayList<>();

    private int bind;
    private boolean enabled;
    private boolean favorite;

    @Getter(AccessLevel.NONE)
    private ModuleManager moduleManager;

    /**
     * Reads {@link ModuleAdd} from the runtime class.
     * Subclasses should not call {@code super(name, ...)} — annotate the class instead.
     */
    protected Module() {
        ModuleAdd meta = resolveMeta(getClass());
        this.name = resolveName(getClass(), meta);
        this.description = meta.description();
        this.category = meta.category();
        this.bind = meta.bind();
        this.defaultEnabled = meta.enabled();
        this.priority = meta.priority();
    }

    private static ModuleAdd resolveMeta(Class<?> type) {
        ModuleAdd meta = type.getAnnotation(ModuleAdd.class);
        if (meta == null) {
            throw new IllegalStateException(
                type.getName() + " must be annotated with @ModuleAdd (name/category/…)"
            );
        }
        return meta;
    }

    private static String resolveName(Class<?> type, ModuleAdd meta) {
        if (meta.name() != null && !meta.name().isBlank()) {
            return meta.name();
        }
        String simple = type.getSimpleName();
        if (simple.endsWith("Module") && simple.length() > "Module".length()) {
            return simple.substring(0, simple.length() - "Module".length());
        }
        return simple;
    }

    public final void toggle() {
        if (moduleManager != null) {
            moduleManager.toggle(this);
        }
    }

    /** Localized display name for HUD / ClickGUI (falls back to internal {@code name}). */
    public String getDisplayName() {
        return SilentiumCore.getInstance().getLanguageManager().moduleName(name);
    }

    public final void setEnabled(boolean enabled) {
        if (moduleManager != null) {
            moduleManager.setEnabled(this, enabled);
            return;
        }
        this.enabled = enabled;
    }

    final void attach(ModuleManager moduleManager) {
        this.moduleManager = moduleManager;
    }

    final void markEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * Reflectively registers every non-static {@link Setting} field on this type hierarchy
     * that was not already added via {@link #addSetting(Setting)}.
     * Called from {@link ModuleManager#register(Module)} after construction.
     */
    final void collectSettings() {
        Class<?> type = getClass();
        // Walk subclass → Module so declaration order per class is preserved top-down.
        List<Class<?>> hierarchy = new ArrayList<>();
        while (type != null && Module.class.isAssignableFrom(type) && type != Module.class) {
            hierarchy.add(type);
            type = type.getSuperclass();
        }
        // Superclass fields first, then subclass (matches typical "base settings then extras").
        for (int i = hierarchy.size() - 1; i >= 0; i--) {
            for (Field field : hierarchy.get(i).getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                if (!Setting.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                field.setAccessible(true);
                try {
                    Object value = field.get(this);
                    if (!(value instanceof Setting<?> setting)) {
                        continue;
                    }
                    if (settings.contains(setting)) {
                        continue;
                    }
                    addSetting(setting);
                } catch (IllegalAccessException exception) {
                    throw new IllegalStateException(
                        "Failed to collect setting field " + field.getName() + " on " + getClass().getName(),
                        exception
                    );
                }
            }
        }
    }

    public void setBind(int bind) {
        if (this.bind == bind) {
            return;
        }
        this.bind = bind;
        SilentiumCore.getInstance().getConfigManager().requestAutoSave();
    }

    public void setFavorite(boolean favorite) {
        if (this.favorite == favorite) {
            return;
        }
        this.favorite = favorite;
        SilentiumCore.getInstance().getConfigManager().requestAutoSave();
    }

    public List<Setting<?>> getSettings() {
        return List.copyOf(settings);
    }

    /**
     * Manual setting registration (still supported). Prefer declaring a field —
     * {@link #collectSettings()} will pick it up automatically.
     */
    protected <T extends Setting<?>> T addSetting(T setting) {
        setting.attach(this);
        settings.add(setting);
        return setting;
    }

    protected void onEnable() {
    }

    protected void onDisable() {
    }
}

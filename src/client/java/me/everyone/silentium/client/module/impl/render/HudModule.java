package me.everyone.silentium.client.module.impl.render;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.Render2DEvent;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.gui.hud.ArmorHudElement;
import me.everyone.silentium.client.gui.hud.ArrayListElement;
import me.everyone.silentium.client.gui.hud.CoordinatesElement;
import me.everyone.silentium.client.gui.hud.CooldownsElement;
import me.everyone.silentium.client.gui.hud.HudContext;
import me.everyone.silentium.client.gui.hud.HudElement;
import me.everyone.silentium.client.gui.hud.KeybindsElement;
import me.everyone.silentium.client.gui.hud.PotionsElement;
import me.everyone.silentium.client.gui.hud.StaffListElement;
import me.everyone.silentium.client.gui.hud.TargetHudElement;
import me.everyone.silentium.client.gui.hud.WatermarkElement;
import me.everyone.silentium.client.gui.hud.setting.HudElementSettingsStore;
import me.everyone.silentium.client.gui.hud.setting.HudElementSettingsUi;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ListSetting;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import me.everyone.silentium.client.util.render.ScissorUtil;
import net.minecraft.client.MinecraftClient;

@ModuleAdd(
    name = "Hud",
    description = "Simple HUD with current client theme",
    category = Category.VISUALS,
    enabled = true
)
public final class HudModule extends Module {

    private final ModeSetting targetMode = addSetting(new ModeSetting("Target", "Drawing esp on target", "Visuals", java.util.List.of("Visuals", "Aura")));
    private final NumberSetting hudScaleSetting = addSetting(new NumberSetting("HudScale", "Overall HUD size", 1.0, 0.75, 1.75, 0.05));
    private final ListSetting options = addSetting(new ListSetting("Elements", "HudElements",
            List.of("ArrayList", "TargetHud", "StaffList", "Keybinds", "Watermark", "PotionsHud", "Cooldowns", "Coordinates", "ArmorHud"),
            List.of("")));

    private final Map<String, Float> anims = new HashMap<>();
    private long lastFrameNanos;

    private final TargetHudElement targetHud = new TargetHudElement();
    private final WatermarkElement watermark = new WatermarkElement();
    private final List<HudElement> elements = List.of(
            watermark,
            new ArrayListElement(),
            new KeybindsElement(),
            targetHud,
            new StaffListElement(),
            new PotionsElement(),
            new CooldownsElement(),
            new CoordinatesElement(),
            new ArmorHudElement()
    );

    private final HudElementSettingsUi settingsUi = new HudElementSettingsUi();

    public HudModule() {
        for (HudElement element : elements) {
            HudElementSettingsStore.get().register(element);
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.getDebugHud().shouldShowDebugHud()) {
            return;
        }

        float dt = deltaTime();
        // Leaving chat (or any non-edit screen) closes element settings.
        // ChatScreenMixin.removed also closes immediately on chat exit.
        if (!SilentiumCore.getInstance().getDragManager().isEditing() && settingsUi.isOpen()) {
            settingsUi.close();
        }

        SilentiumCore.getInstance().getDragManager().beginFrame();
        SilentiumCore.getInstance().getTargetManager().setSourceMode(targetMode.getValue());
        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        HudContext ctx = new HudContext(this, event, theme, dt);

        RenderUtil.beginGlassBatch();
        try {
            for (HudElement element : elements) {
                if (options.isSelected(element.id())) {
                    element.render(ctx);
                }
            }
            // Element settings panel (RMB while chat open) on top of HUD.
            if (SilentiumCore.getInstance().getDragManager().isEditing() || settingsUi.isOpen()) {
                settingsUi.render(event.getDrawContext(), theme, dt, hudScale());
            }
        } finally {
            RenderUtil.endGlassBatch();
            ScissorUtil.clear();
            event.getDrawContext().draw();
            RenderUtil.restoreGuiRenderState();
            // Drop cached GL state flags so the next world/HUD pass re-applies cleanly.
            RenderUtil.invalidateGuiDrawState();
        }
    }

    /** RMB on a HUD element while chat is open — toggle its settings panel. */
    public boolean handleElementRightClick(double mouseX, double mouseY) {
        if (!isEnabled()) {
            return false;
        }
        // Prefer topmost (last drawn / smallest) element under cursor that has settings.
        HudElement best = null;
        float bestArea = Float.MAX_VALUE;
        for (HudElement element : elements) {
            if (!options.isSelected(element.id()) || element.settings().isEmpty()) {
                continue;
            }
            if (!element.contains(mouseX, mouseY)) {
                continue;
            }
            float[] box = element.lastHitbox();
            if (box == null) {
                continue;
            }
            float area = box[2] * box[3];
            if (best == null || area <= bestArea) {
                best = element;
                bestArea = area;
            }
        }
        if (best == null) {
            // Click empty space closes open panel.
            if (settingsUi.isOpen()) {
                settingsUi.close();
                return true;
            }
            return false;
        }
        float[] box = best.lastHitbox();
        settingsUi.toggle(best, box[0], box[1], box[2], box[3]);
        return true;
    }

    public boolean handleSettingsClick(double mouseX, double mouseY, int button) {
        return settingsUi.mouseClicked(mouseX, mouseY, button, hudScale());
    }

    public HudElementSettingsUi settingsUi() {
        return settingsUi;
    }

    private float deltaTime() {
        long now = System.nanoTime();
        float delta = lastFrameNanos == 0L ? 1.0F / 60.0F : (now - lastFrameNanos) / 1_000_000_000.0F;
        lastFrameNanos = now;
        return Math.max(0.001F, Math.min(0.05F, delta));
    }

    public float anim(String key, float target, float dt, float speed) {
        float current = anims.getOrDefault(key, target);
        float next = AnimationUtil.fast(current, target, dt, speed);
        anims.put(key, next);
        return next;
    }

    public float hudScale() {
        return hudScaleSetting.getValue().floatValue();
    }

    public int scaledFont(float size) {
        return Math.max(1, Math.round(size * hudScale()));
    }

    public boolean isElementEnabled(String name) {
        return options.isSelected(name);
    }

    /** @deprecated use TargetHud element settings (RMB in chat) */
    @Deprecated
    public boolean isHeadPulseEnabled() {
        return targetHud.isPulseHeadEnabled();
    }
}

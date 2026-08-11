package me.everyone.silentium.client.gui.hud;

import me.everyone.silentium.client.api.event.events.Render2DEvent;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.module.impl.render.HudModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

public final class HudContext {
    private final HudModule module;
    private final Render2DEvent event;
    private final Theme theme;
    private final float dt;

    public HudContext(HudModule module, Render2DEvent event, Theme theme, float dt) {
        this.module = module;
        this.event = event;
        this.theme = theme;
        this.dt = dt;
    }

    public HudModule module() {
        return module;
    }

    public Render2DEvent event() {
        return event;
    }

    public Theme theme() {
        return theme;
    }

    public float dt() {
        return dt;
    }

    public DrawContext drawContext() {
        return event.getDrawContext();
    }

    public MinecraftClient client() {
        return MinecraftClient.getInstance();
    }

    public float hudScale() {
        return module.hudScale();
    }

    public int scaledFont(float size) {
        return module.scaledFont(size);
    }

    public float anim(String key, float target, float speed) {
        return module.anim(key, target, dt, speed);
    }

    public boolean isEditing() {
        return me.everyone.silentium.client.api.SilentiumCore.getInstance().getDragManager().isEditing();
    }
}

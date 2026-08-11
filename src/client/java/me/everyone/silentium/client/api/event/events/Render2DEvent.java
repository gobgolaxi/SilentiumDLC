package me.everyone.silentium.client.api.event.events;

import me.everyone.silentium.client.api.event.Event;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

public final class Render2DEvent extends Event {
    private final DrawContext drawContext;
    private final RenderTickCounter tickCounter;

    public Render2DEvent(DrawContext drawContext, RenderTickCounter tickCounter) {
        this.drawContext = drawContext;
        this.tickCounter = tickCounter;
    }

    public DrawContext getDrawContext() {
        return drawContext;
    }

    public RenderTickCounter getTickCounter() {
        return tickCounter;
    }
}

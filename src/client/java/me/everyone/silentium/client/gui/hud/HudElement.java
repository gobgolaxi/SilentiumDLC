package me.everyone.silentium.client.gui.hud;

import java.util.Collections;
import java.util.List;
import me.everyone.silentium.client.gui.hud.setting.HudSetting;

public abstract class HudElement {
    private float hitX, hitY, hitW, hitH;
    private boolean hitValid;

    public abstract String id();

    public abstract void render(HudContext ctx);

    public List<? extends HudSetting> settings() {
        return Collections.emptyList();
    }

    protected void setHitbox(float x, float y, float w, float h) {
        hitX = x;
        hitY = y;
        hitW = w;
        hitH = h;
        hitValid = w > 1.0F && h > 1.0F;
    }

    public boolean contains(double mouseX, double mouseY) {
        return hitValid && mouseX >= hitX && mouseX <= hitX + hitW && mouseY >= hitY && mouseY <= hitY + hitH;
    }

    public float[] lastHitbox() {
        return hitValid ? new float[] { hitX, hitY, hitW, hitH } : null;
    }
}

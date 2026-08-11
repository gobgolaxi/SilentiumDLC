package me.everyone.silentium.client.gui.hud;

final class TargetHitParticle {
    float x, y, vx, vy, size, life, maxLife;
    int color;

    TargetHitParticle(float x, float y, float vx, float vy, float size, float life, int color) {
        this.x = x;
        this.y = y;
        this.vx = vx;
        this.vy = vy;
        this.size = size;
        this.life = this.maxLife = life;
        this.color = color;
    }
}

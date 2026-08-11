package me.everyone.silentium.client.gui.hud;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.drag.DragManager.DragValue;
import me.everyone.silentium.client.api.nameprotect.NameProtectUtil;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.gui.hud.setting.HudListSetting;
import me.everyone.silentium.client.gui.hud.setting.HudSetting;
import me.everyone.silentium.client.module.impl.combat.AntiBotModule;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.ServerHpUtil;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

public final class TargetHudElement extends HudElement {
    public static final String OPT_PULSE_HEAD = "PulseHead";
    public static final String OPT_PARTICLES = "Particles";

    private static final long LOCAL_HIT_MS = 450L;
    private static int lastHitId = -1;
    private static long lastHitMs;

    private final HudListSetting hitEffects = new HudListSetting(
        "HitEffects", "hud.settings.target.hit_effects",
        List.of(
            new HudListSetting.Option(OPT_PULSE_HEAD, "hud.settings.target.pulse_head"),
            new HudListSetting.Option(OPT_PARTICLES, "hud.settings.target.particles")
        ),
        List.of(OPT_PULSE_HEAD)
    );

    private final List<TargetHitParticle> particles = new ArrayList<>();
    private float headPulse, healthAnim = -1.0F, targetAnim, nameScrollTime;
    private int lastHurtTime;
    private boolean pendingBurst;

    public static void markLocalAttack(Entity entity) {
        if (entity == null) return;
        lastHitId = entity.getId();
        lastHitMs = System.currentTimeMillis();
    }

    private static boolean ourHit(LivingEntity target) {
        return target != null
            && target.getId() == lastHitId
            && System.currentTimeMillis() - lastHitMs <= LOCAL_HIT_MS;
    }

    @Override
    public String id() {
        return "TargetHud";
    }

    @Override
    public List<? extends HudSetting> settings() {
        return List.of(hitEffects);
    }

    public boolean isPulseHeadEnabled() {
        return hitEffects.isSelected(OPT_PULSE_HEAD);
    }

    public boolean isParticlesEnabled() {
        return hitEffects.isSelected(OPT_PARTICLES);
    }

    @Deprecated
    public boolean isHeadPulseEnabled() {
        return isPulseHeadEnabled();
    }

    @Override
    public void render(HudContext ctx) {
        DrawContext context = ctx.drawContext();
        Theme theme = ctx.theme();
        float dt = ctx.dt();
        float hudScale = ctx.hudScale();

        LivingEntity target = SilentiumCore.getInstance().getTargetManager().getTarget();
        if (target != null && AntiBotModule.isBot(target)) target = null;
        if (target == null && SilentiumCore.getInstance().getDragManager().isEditing()) {
            target = MinecraftClient.getInstance().player;
        }

        if (target != null) {
            if (target.hurtTime > lastHurtTime && ourHit(target)) {
                if (isPulseHeadEnabled()) headPulse = 1.0F;
                if (isParticlesEnabled()) pendingBurst = true;
            }
            lastHurtTime = target.hurtTime;
        } else {
            lastHurtTime = 0;
            particles.clear();
        }

        headPulse = AnimationUtil.fast(headPulse, 0.0F, dt, 8.0F);
        tickParticles(dt);
        targetAnim = AnimationUtil.fast(targetAnim, target != null ? 1.0F : 0.0F, dt, 12.0F);

        float width = 154.0F * hudScale;
        float height = 52.0F * hudScale;
        DragValue drag = SilentiumCore.getInstance().getDragManager()
            .get("hud_target_hud", 8.0F * hudScale, 96.0F * hudScale, width, height);
        float baseX = drag.getX();
        float baseY = drag.getY();
        if (targetAnim > 0.01F || SilentiumCore.getInstance().getDragManager().isEditing()) {
            setHitbox(baseX, baseY, width, height);
        }

        if (targetAnim > 0.01F && target != null) {
            float a = Math.min(1.0F, targetAnim);
            float panelScale = 0.92F + 0.08F * a;
            float w = width * panelScale;
            float h = height * panelScale;
            float x = baseX + (width - w) * 0.5F;
            float y = baseY + (height - h) * 0.5F;

            FontRenderer nameFont = Fonts.quicksand().bold(ctx.scaledFont(11.0F));
            FontRenderer bodyFont = Fonts.quicksand().regular(ctx.scaledFont(9.0F));

            RenderUtil.drawShadow(x, y, w, h, 8.0F * hudScale, 6.0F * hudScale, 1.0F, HudDraw.fade(theme.shadowColor(), a));
            HudDraw.drawHudPanel(context, theme, x, y, w, h, 8.0F * hudScale, ColorUtil.withAlpha(theme.panelBottomRight(), 205), a);

            float faceSize = 36.0F * hudScale;
            float faceX = x + 9.0F * hudScale;
            float faceY = y + 8.0F * hudScale;
            float contentX = faceX + faceSize + 9.0F * hudScale;
            float contentMaxW = Math.max(8.0F, x + w - contentX - 9.0F * hudScale);
            float headScale = isPulseHeadEnabled()
                ? 1.0F + (float) Math.sin(Math.min(1.0F, headPulse) * Math.PI) * 0.22F
                : 1.0F;
            float pulsed = faceSize * headScale;
            float hx = faceX - (pulsed - faceSize) * 0.5F;
            float hy = faceY - (pulsed - faceSize) * 0.5F;

            if (pendingBurst) {
                pendingBurst = false;
                spawnParticles(theme, hx + pulsed * 0.5F, hy + pulsed * 0.5F, hudScale);
            }

            drawHead(ctx, theme, target, hx, hy, pulsed);
            drawParticles(context, a);

            String name = targetName(target);
            float nameY = y + 9.0F * hudScale;
            int nameCol = HudDraw.fade(theme.hudText(), a);
            if (nameFont.getWidth(name) > contentMaxW + 0.5F) {
                nameScrollTime += dt;
                nameFont.drawScrolling(context, name, contentX, nameY, contentMaxW, nameCol, nameScrollTime);
            } else {
                nameScrollTime = 0.0F;
                nameFont.draw(context, name, contentX, nameY, nameCol);
            }

            float health = Math.max(0.0F, target.getHealth());
            float maxHealth = Math.max(1.0F, target.getMaxHealth());
            if (target instanceof PlayerEntity tp) {
                var sb = ServerHpUtil.getServerHp(tp.getGameProfile().getName());
                if (sb.isPresent()) {
                    health = (float) sb.getAsDouble();
                    maxHealth = Math.max(maxHealth, health);
                }
            }
            float progress = MathHelper.clamp(health / maxHealth, 0.0F, 1.0F);
            if (healthAnim < 0.0F) healthAnim = progress;
            healthAnim = AnimationUtil.fast(healthAnim, progress, dt, 10.0F);

            float barX = contentX;
            float barY = y + 33.0F * hudScale;
            float barW = x + w - barX - 9.0F * hudScale;
            float fill = MathHelper.clamp(healthAnim, 0.0F, 1.0F);
            RenderUtil.drawRound(context, barX, barY, barW, 6.0F * hudScale, 3.0F * hudScale, HudDraw.fade(0x60000000, a));
            RenderUtil.drawRound(context, barX, barY, Math.max(6.0F * hudScale, barW * fill), 6.0F * hudScale, 3.0F * hudScale,
                HudDraw.fade(HudDraw.blend(theme.accentSecondary(), theme.accent(), fill), a));
            bodyFont.draw(context, String.format(Locale.US, "%.1f", health), contentX, y + 21.0F * hudScale,
                HudDraw.fade(theme.textSecondary(), a));
        }

        SilentiumCore.getInstance().getDragManager().renderOutline(context, drag, theme);
    }

    private void spawnParticles(Theme theme, float cx, float cy, float scale) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int a = theme.accent(), b = theme.accentSecondary();
        for (int i = 0, n = rng.nextInt(10, 16); i < n; i++) {
            double ang = rng.nextDouble(Math.PI * 2.0);
            float sp = (40.0F + rng.nextFloat() * 70.0F) * scale;
            particles.add(new TargetHitParticle(
                cx, cy,
                (float) Math.cos(ang) * sp,
                (float) Math.sin(ang) * sp - 18.0F * scale,
                (3.0F + rng.nextFloat() * 5.0F) * scale,
                0.35F + rng.nextFloat() * 0.45F,
                rng.nextBoolean() ? a : b
            ));
        }
    }

    private void tickParticles(float dt) {
        Iterator<TargetHitParticle> it = particles.iterator();
        while (it.hasNext()) {
            TargetHitParticle p = it.next();
            p.life -= dt;
            if (p.life <= 0.0F) {
                it.remove();
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.vy += 120.0F * dt;
            p.vx *= (float) Math.exp(-1.8 * dt);
            p.vy *= (float) Math.exp(-0.6 * dt);
        }
        while (particles.size() > 64) particles.remove(0);
    }

    private void drawParticles(DrawContext context, float alpha) {
        for (TargetHitParticle p : particles) {
            float t = MathHelper.clamp(p.life / Math.max(p.maxLife, 0.001F), 0.0F, 1.0F);
            float fade = t < 0.15F ? t / 0.15F : t;
            float size = p.size * (0.65F + 0.55F * t);
            float half = size * 0.5F;
            int coreA = MathHelper.clamp(Math.round(220.0F * fade * alpha), 0, 255);
            int glowA = MathHelper.clamp(Math.round(90.0F * fade * alpha), 0, 255);
            RenderUtil.drawRound(context, p.x - half * 1.35F, p.y - half * 1.35F, size * 1.35F, size * 1.35F,
                half * 1.35F, ColorUtil.withAlpha(p.color, glowA));
            RenderUtil.drawRound(context, p.x - half, p.y - half, size, size, half, ColorUtil.withAlpha(p.color, coreA));
        }
    }

    private static String targetName(LivingEntity target) {
        if (target instanceof PlayerEntity player) {
            return NameProtectUtil.protectString(player.getGameProfile().getName());
        }
        return NameProtectUtil.protectString(target.getName().getString());
    }

    private void drawHead(HudContext ctx, Theme theme, LivingEntity target, float x, float y, float size) {
        DrawContext dc = ctx.drawContext();
        if (target instanceof AbstractClientPlayerEntity p) {
            var tex = p.getSkinTextures().texture();
            RenderUtil.drawRoundImage(dc, tex, x, y, 8.0F, 8.0F, size, size, 6.0F, 8.0F, 8.0F, 64.0F, 64.0F, 0xFFFFFFFF);
            RenderUtil.drawRoundImage(dc, tex, x, y, 40.0F, 8.0F, size, size, 6.0F, 8.0F, 8.0F, 64.0F, 64.0F, 0xFFFFFFFF);
            return;
        }
        Identifier tex = mobTexture(target, ctx.event().getTickCounter().getTickDelta(false));
        if (tex != null) {
            RenderUtil.drawRoundImage(dc, tex, x, y, 8.0F, 8.0F, size, size, 6.0F, 8.0F, 8.0F, 64.0F, 64.0F, 0xFFFFFFFF);
        } else {
            RenderUtil.drawRound(dc, x, y, size, size, 6.0F, theme.accent());
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Identifier mobTexture(LivingEntity target, float tickDelta) {
        try {
            var renderer = MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(target);
            if (renderer instanceof LivingEntityRenderer living) {
                var state = living.getAndUpdateRenderState(target, tickDelta);
                if (state instanceof LivingEntityRenderState livingState) {
                    return living.getTexture(livingState);
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}

package me.everyone.silentium.client.api.fakeplayer;

import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.AttackEvent;
import me.everyone.silentium.client.api.event.events.EntityStatusEvent;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.util.combat.PerfectCritUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

public final class FakePlayerManager {
    public static final String FAKE_NAME = "SIlentium";
    private static final int FAKE_ENTITY_ID = 1_337_337;
    private static final float DEFAULT_HEALTH = 20.0F;
    private static final int REGEN_TICK_INTERVAL = 10;
    private static final float REGEN_PER_TICK = 1.0F;
    /** Entity status byte for totem of undying pop (vanilla). */
    private static final byte STATUS_TOTEM_POP = 35;
    private static final UUID FAKE_UUID = UUID.nameUUIDFromBytes(
        ("OfflinePlayer:" + FAKE_NAME).getBytes(StandardCharsets.UTF_8)
    );

    private OtherClientPlayerEntity fakePlayer;
    private long lastTotemPopTick = Long.MIN_VALUE;

    public boolean spawn() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return false;
        }

        remove();

        ClientWorld world = client.world;
        if (world.getEntityById(FAKE_ENTITY_ID) != null) {
            world.removeEntity(FAKE_ENTITY_ID, Entity.RemovalReason.DISCARDED);
        }

        OtherClientPlayerEntity entity = new OtherClientPlayerEntity(world, new GameProfile(FAKE_UUID, FAKE_NAME));
        entity.setId(FAKE_ENTITY_ID);
        entity.setHealth(DEFAULT_HEALTH);
        entity.setAbsorptionAmount(0.0F);
        entity.setMainArm(Arm.RIGHT);
        entity.setNoGravity(true);
        entity.setVelocity(Vec3d.ZERO);
        entity.setCustomNameVisible(true);

        Vec3d spawnPos = getSpawnPosition(client.player);
        float yaw = client.player.getYaw() + 180.0F;
        entity.refreshPositionAndAngles(spawnPos.x, spawnPos.y, spawnPos.z, yaw, 0.0F);
        entity.setHeadYaw(yaw);
        entity.setBodyYaw(yaw);
        entity.prevHeadYaw = yaw;
        entity.prevBodyYaw = yaw;

        ensureOffhandTotem(entity);
        world.addEntity(entity);
        fakePlayer = entity;
        lastTotemPopTick = Long.MIN_VALUE;
        return true;
    }

    public boolean remove() {
        if (fakePlayer == null) {
            return false;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world != null && client.world.getEntityById(fakePlayer.getId()) != null) {
            client.world.removeEntity(fakePlayer.getId(), Entity.RemovalReason.DISCARDED);
        }

        fakePlayer = null;
        lastTotemPopTick = Long.MIN_VALUE;
        return true;
    }

    public boolean toggle() {
        if (isSpawned()) {
            remove();
            return false;
        }

        return spawn();
    }

    public boolean isSpawned() {
        return fakePlayer != null && !fakePlayer.isRemoved();
    }

    public OtherClientPlayerEntity getFakePlayer() {
        return isSpawned() ? fakePlayer : null;
    }

    public static boolean isFake(Entity entity) {
        return entity instanceof OtherClientPlayerEntity && FAKE_UUID.equals(entity.getUuid());
    }

    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        if (fakePlayer == null) {
            return;
        }

        if (client.player == null || client.world == null || fakePlayer.getWorld() != client.world) {
            remove();
            return;
        }

        if (client.world.getEntityById(fakePlayer.getId()) != fakePlayer) {
            fakePlayer = null;
            return;
        }

        // Don't force-revive on the same tick as a totem pop — let the pop sequence finish.
        long time = client.world.getTime();
        if (fakePlayer.getHealth() <= 0.0F && time != lastTotemPopTick) {
            fakePlayer.setHealth(1.0F);
        }

        if (fakePlayer.hasStatusEffect(StatusEffects.REGENERATION)
            && fakePlayer.getHealth() < DEFAULT_HEALTH
            && time % REGEN_TICK_INTERVAL == 0L) {
            fakePlayer.setHealth(Math.min(DEFAULT_HEALTH, fakePlayer.getHealth() + REGEN_PER_TICK));
        }

        fakePlayer.setVelocity(Vec3d.ZERO);
        fakePlayer.setNoGravity(true);
        if (fakePlayer.getOffHandStack().isEmpty()
            || !fakePlayer.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) {
            // Delay re-equip one tick after pop so status/particles see empty→totem correctly.
            if (time != lastTotemPopTick) {
                ensureOffhandTotem(fakePlayer);
            }
        }

        float yaw = client.player.getYaw() + 180.0F;
        fakePlayer.setYaw(yaw);
        fakePlayer.setHeadYaw(yaw);
        fakePlayer.setBodyYaw(yaw);
    }

    @EventHandler
    private void onAttack(AttackEvent event) {
        if (fakePlayer == null || event.getTarget() != fakePlayer) {
            // Also match by id/uuid in case of proxy wrappers.
            if (fakePlayer == null || event.getTarget() == null || !isFake(event.getTarget())) {
                return;
            }
        }

        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity attacker = client.player;
        if (attacker == null || client.world == null) {
            return;
        }

        if (fakePlayer.getHealth() <= 0.0F) {
            fakePlayer.setHealth(1.0F);
            fakePlayer.setAbsorptionAmount(0.0F);
        }

        // Visual hurt
        fakePlayer.clientDamage(attacker.getDamageSources().playerAttack(attacker));
        fakePlayer.animateDamage(attacker.getYaw());
        fakePlayer.setAttacker(attacker);
        fakePlayer.hurtTime = fakePlayer.maxHurtTime = 10;
        fakePlayer.limbAnimator.setSpeed(1.5F);

        Vec3d push = attacker.getRotationVec(1.0F).multiply(0.35D);
        fakePlayer.addVelocity(push.x, 0.08D, push.z);

        float damage = computeDamage(attacker);
        boolean critical = isCriticalHit(attacker);
        float cooldown = attacker.getAttackCooldownProgress(0.5F);

        // Attack sounds (client-side) — must use ClientWorld overloads that actually hear locally.
        if (critical) {
            damage *= 1.5F;
            attacker.addCritParticles(fakePlayer);
            playLocalSound(fakePlayer, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.0F, 1.0F);
        } else if (cooldown > 0.9F) {
            playLocalSound(fakePlayer, SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 1.0F, 1.0F);
        } else if (cooldown > 0.5F) {
            playLocalSound(fakePlayer, SoundEvents.ENTITY_PLAYER_ATTACK_WEAK, 1.0F, 1.0F);
        } else {
            playLocalSound(fakePlayer, SoundEvents.ENTITY_PLAYER_ATTACK_NODAMAGE, 1.0F, 1.0F);
        }
        playLocalSound(fakePlayer, SoundEvents.ENTITY_PLAYER_HURT, 0.85F, 1.0F);

        float combinedHealth = fakePlayer.getHealth() + fakePlayer.getAbsorptionAmount();
        float remaining = combinedHealth - damage;
        if (remaining > 0.0F) {
            applyDamage(fakePlayer, damage);
            return;
        }

        long worldTime = client.world.getTime();
        // One totem pop per world tick max.
        if (worldTime != lastTotemPopTick) {
            triggerTotemPop(fakePlayer, worldTime);
            return;
        }

        fakePlayer.setHealth(1.0F);
    }

    private float computeDamage(ClientPlayerEntity attacker) {
        float cooldown = attacker.getAttackCooldownProgress(0.5F);
        double attributeDamage = attacker.getAttributeValue(EntityAttributes.ATTACK_DAMAGE);
        float scaledDamage = (float) (attributeDamage * (0.2F + cooldown * cooldown * 0.8F));
        return Math.max(1.0F, scaledDamage);
    }

    private boolean isCriticalHit(ClientPlayerEntity attacker) {
        return attacker.getAttackCooldownProgress(0.5F) > 0.9F && PerfectCritUtil.canCrit(attacker);
    }

    private void applyDamage(OtherClientPlayerEntity entity, float damage) {
        float absorption = entity.getAbsorptionAmount();
        if (absorption > 0.0F) {
            float absorbed = Math.min(absorption, damage);
            entity.setAbsorptionAmount(absorption - absorbed);
            damage -= absorbed;
        }

        if (damage > 0.0F) {
            entity.setHealth(Math.max(0.0F, entity.getHealth() - damage));
        }
    }

    private void triggerTotemPop(OtherClientPlayerEntity entity, long worldTime) {
        lastTotemPopTick = worldTime;
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;

        // Consume totem visually first.
        entity.setStackInHand(Hand.OFF_HAND, ItemStack.EMPTY);

        // Lethal-looking flash then revive (vanilla order).
        entity.setHealth(0.0F);

        // Vanilla status 35 = totem particles + base SFX on LivingEntity.handleStatus.
        // Also force explicit client FX — handleStatus alone is unreliable on OtherClientPlayerEntity.
        entity.handleStatus(STATUS_TOTEM_POP);
        spawnTotemParticles(entity);
        playLocalSound(entity, SoundEvents.ITEM_TOTEM_USE, 1.0F, 1.0F);

        // Custom ParticlesModule listens to EntityStatusEvent (normally from S2C packets only).
        SilentiumCore.getInstance().getEventBus().post(new EntityStatusEvent(entity, STATUS_TOTEM_POP));

        entity.clearStatusEffects();
        entity.setHealth(1.0F);
        entity.setAbsorptionAmount(8.0F);
        entity.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 900, 1));
        entity.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 100, 1));
        entity.addStatusEffect(new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, 800, 0));
        entity.setVelocity(Vec3d.ZERO);
        entity.hurtTime = entity.maxHurtTime = 10;

        // Re-equip next tick (onTick) so pop FX doesn't instantly show a fresh totem.
        if (world != null) {
            // Keep empty this tick intentionally.
        }
    }

    private void spawnTotemParticles(OtherClientPlayerEntity entity) {
        ClientWorld world = MinecraftClient.getInstance().world;
        if (world == null) {
            return;
        }

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double x = entity.getX();
        double y = entity.getBodyY(0.5D);
        double z = entity.getZ();

        // Dense burst similar to vanilla totem pop.
        for (int i = 0; i < 64; i++) {
            double vx = rng.nextGaussian() * 0.35D;
            double vy = rng.nextGaussian() * 0.35D;
            double vz = rng.nextGaussian() * 0.35D;
            world.addParticle(
                ParticleTypes.TOTEM_OF_UNDYING,
                x + rng.nextGaussian() * 0.25D,
                y + rng.nextGaussian() * 0.35D,
                z + rng.nextGaussian() * 0.25D,
                vx, vy, vz
            );
        }
        world.addParticle(ParticleTypes.FLASH, x, y, z, 0.0D, 0.0D, 0.0D);
    }

    /**
     * Client-only sound that actually reaches the local speaker.
     * {@code World#playSound(null, ...)} often no-ops / routes wrong on ClientWorld.
     */
    private void playLocalSound(Entity entity, SoundEvent sound, float volume, float pitch) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || entity == null || sound == null) {
            return;
        }

        ClientWorld world = client.world;
        // ClientWorld position overload always reaches the local speaker.
        // (World#playSound(null, ...) is for server broadcast and often silent on client.)
        world.playSound(
            entity.getX(),
            entity.getY() + entity.getStandingEyeHeight() * 0.5D,
            entity.getZ(),
            sound,
            SoundCategory.PLAYERS,
            volume,
            pitch,
            false
        );
    }

    private Vec3d getSpawnPosition(PlayerEntity player) {
        Vec3d look = player.getRotationVec(1.0F);
        Vec3d flatLook = new Vec3d(look.x, 0.0D, look.z);
        if (flatLook.lengthSquared() < 1.0E-4D) {
            flatLook = new Vec3d(0.0D, 0.0D, 1.0D);
        } else {
            flatLook = flatLook.normalize();
        }

        return player.getPos().add(flatLook.multiply(3.0D)).add(0.0D, 0.1D, 0.0D);
    }

    private void ensureOffhandTotem(OtherClientPlayerEntity entity) {
        ItemStack offhand = entity.getStackInHand(Hand.OFF_HAND);
        if (!offhand.isOf(Items.TOTEM_OF_UNDYING) || offhand.getCount() != 1) {
            entity.setStackInHand(Hand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        }
    }
}

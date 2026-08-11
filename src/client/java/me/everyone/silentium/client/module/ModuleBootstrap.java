package me.everyone.silentium.client.module;

import me.everyone.silentium.client.module.impl.combat.*;
import me.everyone.silentium.client.module.impl.misc.*;
import me.everyone.silentium.client.module.impl.movement.*;
import me.everyone.silentium.client.module.impl.player.*;
import me.everyone.silentium.client.module.impl.render.*;

/**
 * Registers all default modules. Each module is annotated with {@link ModuleAdd}
 * and constructed via its no-arg constructor (settings fields auto-collected).
 */
public final class ModuleBootstrap {
    private ModuleBootstrap() {
    }

    public static void registerDefaults(ModuleManager moduleManager) {
        // misc
        moduleManager.register(new ClickGuiModule());
        moduleManager.register(new AutoDuelModule());
        moduleManager.register(new NoFriendDamageModule());
        moduleManager.register(new MiddleClickFriendsModule());
        moduleManager.register(new NameProtectModule());
        moduleManager.register(new ServerHelperModule());
        moduleManager.register(new DiscordRpcModule());
        moduleManager.register(new OptimizationModule());

        // visuals
        moduleManager.register(new HudModule());
        moduleManager.register(new AnimationsModule());
        moduleManager.register(new CustomFovModule());
        moduleManager.register(new AspectRatioModule());
        moduleManager.register(new FullbrightModule());
        moduleManager.register(new AmbienceModule());
        moduleManager.register(new BlockEspModule());
        moduleManager.register(new CustomSkyModule());
        moduleManager.register(new NoRenderModule());
        moduleManager.register(new PredictionsModule());
        moduleManager.register(new NotificationsModule());
        moduleManager.register(new SwingAnimationsModule());
        moduleManager.register(new CustomHandsModule());
        moduleManager.register(new HandsShaderModule());
        moduleManager.register(new ArrowsModule());
        moduleManager.register(new TracesModule());
        moduleManager.register(new ParticlesModule());
        moduleManager.register(new SeeInvisiblesModule());
        moduleManager.register(new NameTagsModule());
        moduleManager.register(new ItemEspModule());
        moduleManager.register(new TargetEspModule());
        moduleManager.register(new HitColorModule());
        moduleManager.register(new ItemReplacerModule());

        // combat
        moduleManager.register(new VelocityModule());
        moduleManager.register(new KillAuraModule());
        moduleManager.register(new CriticalsModule());
        moduleManager.register(new ElytraPredictModule());
        moduleManager.register(new AutoExplosionModule());
        moduleManager.register(new AimAssistModule());
        moduleManager.register(new TriggerBotModule());
        moduleManager.register(new HitboxModule());
        moduleManager.register(new AntiBotModule());
        moduleManager.register(new AutoTotemModule());
        moduleManager.register(new MaceDamageModule());

        // movement
        moduleManager.register(new LongJumpModule());
        moduleManager.register(new AutoSprintModule());
        moduleManager.register(new ElytraMotionModule());
        moduleManager.register(new ElytraBoosterModule());
        moduleManager.register(new ElytraFlyModule());
        moduleManager.register(new BoatFlyModule());
        moduleManager.register(new AirStuckModule());
        moduleManager.register(new FlyModule());
        moduleManager.register(new SpeedModule());
        moduleManager.register(new NoSlowModule());
        moduleManager.register(new NoPushModule());
        moduleManager.register(new NoJumpDelayModule());
        moduleManager.register(new NoWebModule());

        // player
        moduleManager.register(new ScaffoldModule());
        moduleManager.register(new MiddleClickPearlModule());
        moduleManager.register(new FastUseModule());
        moduleManager.register(new AutoToolModule());
        moduleManager.register(new NukerModule());
        moduleManager.register(new ElytraHelperModule());
        moduleManager.register(new ChestStealerModule());
        moduleManager.register(new InventoryMoveModule());
        moduleManager.register(new ItemScrollerModule());
    }
}

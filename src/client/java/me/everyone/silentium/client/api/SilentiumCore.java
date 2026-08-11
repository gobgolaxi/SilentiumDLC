package me.everyone.silentium.client.api;

import me.everyone.silentium.client.SilentiumClient;
import me.everyone.silentium.client.api.social.AltManager;
import me.everyone.silentium.client.api.command.CommandManager;
import me.everyone.silentium.client.api.command.MacroManager;
import me.everyone.silentium.client.api.config.ConfigManager;
import me.everyone.silentium.client.api.drag.DragManager;
import me.everyone.silentium.client.api.lang.LanguageManager;
import me.everyone.silentium.client.api.event.EventBus;
import me.everyone.silentium.client.api.event.events.Render2DEvent;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.api.fakeplayer.FakePlayerManager;
import me.everyone.silentium.client.api.social.FriendManager;
import me.everyone.silentium.client.api.social.StaffManager;
import me.everyone.silentium.client.module.ModuleManager;
import me.everyone.silentium.client.module.ModuleBootstrap;
import me.everyone.silentium.client.api.notification.NotificationManager;
import me.everyone.silentium.client.api.rotation.RotationManager;
import me.everyone.silentium.client.util.combat.steal.RotationStealEngine;
import me.everyone.silentium.client.util.font.FontManager;
import me.everyone.silentium.client.render.itemesp.ItemEspRenderer;
import me.everyone.silentium.client.render.nametag.NameTagRenderer;
import me.everyone.silentium.client.render.projectile.PredictionsRenderer;
import me.everyone.silentium.client.render.shader.ShaderManager;
import me.everyone.silentium.client.api.target.TargetManager;
import me.everyone.silentium.client.api.theme.ThemeManager;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class SilentiumCore {
    private static final SilentiumCore INSTANCE = new SilentiumCore();

    private final EventBus eventBus = new EventBus();
    private final ModuleManager moduleManager = new ModuleManager(eventBus);
    private final ShaderManager shaderManager = new ShaderManager();
    private final FontManager fontManager = new FontManager();
    private final ThemeManager themeManager = new ThemeManager();
    private final FriendManager friendManager = new FriendManager();
    private final StaffManager staffManager = new StaffManager();
    private final AltManager altManager = new AltManager();
    private final CommandManager commandManager = new CommandManager();
    private final MacroManager macroManager = new MacroManager();
    private final ConfigManager configManager = new ConfigManager();
    private final LanguageManager languageManager = new LanguageManager();
    private final DragManager dragManager = new DragManager();
    private final TargetManager targetManager = new TargetManager();
    private final NotificationManager notificationManager = new NotificationManager();
    private final FakePlayerManager fakePlayerManager = new FakePlayerManager();
    private final RotationManager rotationManager = new RotationManager();
    private final RotationStealEngine rotationStealEngine = new RotationStealEngine();
    private final PredictionsRenderer predictionsRenderer = new PredictionsRenderer();
    private final GpsManager gpsManager = new GpsManager();
    private boolean panicActive;

    private final ScheduledExecutorService heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "silentium-heartbeat");
        t.setDaemon(true);
        return t;
    });

    private SilentiumCore() {
    }

    public static SilentiumCore getInstance() {
        return INSTANCE;
    }

    public void initialize() {
      //  NativeAuthBridge.initialize();
        heartbeatExecutor.scheduleAtFixedRate(() -> {
            try {
           //     NativeAuthBridge.sendHeartbeat();
           //     NativeAuthBridge.verifyHeartbeat();
            } catch (Throwable ignored) {
            }
        }, 5, 5, TimeUnit.SECONDS);

        eventBus.register(moduleManager);
        eventBus.register(notificationManager);
        eventBus.register(fakePlayerManager);
        eventBus.register(rotationStealEngine);

        MinecraftClient client = MinecraftClient.getInstance();
        friendManager.initialize(client.runDirectory.toPath());
        staffManager.initialize(client.runDirectory.toPath());
        altManager.initialize(client.runDirectory.toPath());
        themeManager.initialize(client.runDirectory.toPath());
        dragManager.initialize(client.runDirectory.toPath());
        rotationStealEngine.initialize(client.runDirectory.toPath());
        languageManager.initialize();
        ModuleBootstrap.registerDefaults(moduleManager);
        moduleManager.enableDefaultModules();
        commandManager.initialize();

        ClientTickEvents.END_CLIENT_TICK.register(minecraftClient -> {
            targetManager.update(minecraftClient);
            configManager.tickAutoSave();
            eventBus.post(new TickEvent(minecraftClient));
        });
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            float td = tickCounter.getTickDelta(false);
            NameTagRenderer.render2D(context, td);
            ItemEspRenderer.render2D(context, td);
            gpsManager.render2D(context, td);
            predictionsRenderer.render2D(context, td);
            eventBus.post(new Render2DEvent(context, tickCounter));
        });
        WorldRenderEvents.LAST.register(targetManager::renderTargetEsp);
        WorldRenderEvents.LAST.register(predictionsRenderer::render);
        WorldRenderEvents.LAST.register(predictionsRenderer::captureMatrices);
        WorldRenderEvents.LAST.register(gpsManager::captureMatrices);
        WorldRenderEvents.LAST.register(NameTagRenderer::captureMatrices);
        WorldRenderEvents.LAST.register(ItemEspRenderer::captureMatrices);
        WorldRenderEvents.LAST.register(ctx -> moduleManager.getByClass(me.everyone.silentium.client.module.impl.player.ScaffoldModule.class).ifPresent(m -> m.renderBlocks(ctx)));
        WorldRenderEvents.LAST.register(ctx -> moduleManager.getByClass(me.everyone.silentium.client.module.impl.render.BlockEspModule.class).ifPresent(m -> m.render(ctx)));
        WorldRenderEvents.AFTER_SETUP.register(ctx -> moduleManager.getByClass(me.everyone.silentium.client.module.impl.render.CustomSkyModule.class).ifPresent(m -> m.render(ctx)));
        WorldRenderEvents.LAST.register(ctx -> moduleManager.getByClass(me.everyone.silentium.client.module.impl.render.ParticlesModule.class).ifPresent(m -> m.renderWorld(ctx)));
        WorldRenderEvents.LAST.register(ctx -> moduleManager.getByClass(me.everyone.silentium.client.module.impl.combat.KillAuraModule.class).ifPresent(m -> m.renderPredictBox(ctx)));

        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            private static final Identifier ID = Identifier.of(SilentiumClient.MOD_ID, "client_asset_reload");

            @Override
            public Identifier getFabricId() {
                return ID;
            }

            @Override
            public void reload(ResourceManager manager) {
                fontManager.reload(manager);
                languageManager.reload(manager);
                client.execute(() -> shaderManager.reload(client.getResourceManager()));
            }
        });

        client.execute(() -> {
            configManager.initialize(client.runDirectory.toPath());
            client.execute(() -> {
                shaderManager.reload(client.getResourceManager());
                fontManager.reload(client.getResourceManager());
                languageManager.reload(client.getResourceManager());
            });
        });
    }

    public EventBus getEventBus() { return eventBus; }
    public ModuleManager getModuleManager() { return moduleManager; }
    public ShaderManager getShaderManager() { return shaderManager; }
    public FontManager getFontManager() { return fontManager; }
    public LanguageManager getLanguageManager() { return languageManager; }
    public ThemeManager getThemeManager() { return themeManager; }
    public FriendManager getFriendManager() { return friendManager; }
    public StaffManager getStaffManager() { return staffManager; }
    public AltManager getAltManager() { return altManager; }
    public CommandManager getCommandManager() { return commandManager; }
    public MacroManager getMacroManager() { return macroManager; }
    public ConfigManager getConfigManager() { return configManager; }
    public DragManager getDragManager() { return dragManager; }
    public TargetManager getTargetManager() { return targetManager; }
    public NotificationManager getNotificationManager() { return notificationManager; }
    public FakePlayerManager getFakePlayerManager() { return fakePlayerManager; }
    public RotationManager getRotationManager() { return rotationManager; }
    public RotationStealEngine getRotationStealEngine() { return rotationStealEngine; }
    public GpsManager getGpsManager() { return gpsManager; }
    public boolean isPanicActive() { return panicActive; }
    public void setPanicActive(boolean panicActive) { this.panicActive = panicActive; }

    public void openClickGui() {
        if (panicActive) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        me.everyone.silentium.client.util.SoundUtils.playMenuOpen();
        client.setScreen(new me.everyone.silentium.client.gui.clickgui.ClickGuiScreen());
    }
}

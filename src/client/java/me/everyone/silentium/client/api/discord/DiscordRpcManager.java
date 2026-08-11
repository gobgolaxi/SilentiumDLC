package me.everyone.silentium.client.api.discord;

import club.minnced.discord.rpc.DiscordEventHandlers;
import club.minnced.discord.rpc.DiscordRPC;
import club.minnced.discord.rpc.DiscordRichPresence;
import dev.raiska.j2c.NativeAuthBridge;
import java.util.ArrayList;
import java.util.List;
import me.everyone.silentium.client.SilentiumClient;
import me.everyone.silentium.client.module.impl.misc.DiscordRpcModule;

public final class DiscordRpcManager {
    private static final String APPLICATION_ID = "1526583521001607308";
    private static final long CALLBACK_SLEEP_MS = 2000L;
    private static final String DEFAULT_DETAILS = "Silentium";
    private static final String LARGE_IMAGE_KEY = "logo";
    private static final String DEFAULT_IMAGE_TEXT = "Silentium Client";
    private static final DiscordRpcManager INSTANCE = new DiscordRpcManager();

    private DiscordRPC rpc;
    private boolean nativeLoadAttempted;
    private boolean nativeAvailable;
    private volatile boolean running;
    private String activeApplicationId = "";
    private String lastDetails = "";
    private String lastState = "";
    private String lastImageKey = "";
    private String lastImageText = "";
    private long startTimestampSeconds;
    private Thread callbackThread;

    private DiscordRpcManager() {
    }

    public static DiscordRpcManager getInstance() {
        return INSTANCE;
    }

    public synchronized void tick(DiscordRpcModule module) {
        if (!ensureNativeLoaded()) {
            return;
        }

        String applicationId = APPLICATION_ID;
        if (!running || !applicationId.equals(activeApplicationId)) {
            start(applicationId);
        }

        if (!running || rpc == null) {
            return;
        }

        String details = buildDetails(module);
        String state = buildState(module);
        String imageKey = LARGE_IMAGE_KEY;
        String imageText = DEFAULT_IMAGE_TEXT;

        if (details.equals(lastDetails)
            && state.equals(lastState)
            && imageKey.equals(lastImageKey)
            && imageText.equals(lastImageText)) {
            return;
        }

        try {
            DiscordRichPresence presence = new DiscordRichPresence();
            presence.startTimestamp = startTimestampSeconds;
            presence.details = details;
            presence.state = state;
            presence.largeImageKey = imageKey.isEmpty() ? null : imageKey;
            presence.largeImageText = imageText;
            rpc.Discord_UpdatePresence(presence);

            lastDetails = details;
            lastState = state;
            lastImageKey = imageKey;
            lastImageText = imageText;
        } catch (Throwable throwable) {
            SilentiumClient.LOGGER.warn("Failed to update Discord RPC presence, disabling RPC", throwable);
            markNativeUnavailable();
            stop();
        }
    }

    public synchronized void stop() {
        if (!running) {
            return;
        }

        running = false;
        if (callbackThread != null) {
            callbackThread.interrupt();
            callbackThread = null;
        }

        if (rpc != null) {
            try {
                rpc.Discord_ClearPresence();
            } catch (Throwable ignored) {
            }

            try {
                rpc.Discord_Shutdown();
            } catch (Throwable ignored) {
            }
        }

        activeApplicationId = "";
        lastDetails = "";
        lastState = "";
        lastImageKey = "";
        lastImageText = "";
        startTimestampSeconds = 0L;
    }

    private void start(String applicationId) {
        stop();

        if (!ensureNativeLoaded() || rpc == null) {
            return;
        }

        try {
            DiscordEventHandlers handlers = new DiscordEventHandlers();
            rpc.Discord_Initialize(applicationId, handlers, true, "");
            running = true;
            activeApplicationId = applicationId;
            startTimestampSeconds = System.currentTimeMillis() / 1000L;
            callbackThread = new Thread(this::runCallbacks, "silentium-discord-rpc");
            callbackThread.setDaemon(true);
            callbackThread.start();
        } catch (Throwable throwable) {
            SilentiumClient.LOGGER.warn("Failed to start Discord RPC, running without it", throwable);
            running = false;
            activeApplicationId = "";
            markNativeUnavailable();
        }
    }

    private void runCallbacks() {
        while (running) {
            try {
                if (rpc != null) {
                    rpc.Discord_RunCallbacks();
                }
                Thread.sleep(CALLBACK_SLEEP_MS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            } catch (Throwable ignored) {
            }
        }
    }


    private static final String NATIVE_DLL_PATH =
        "C:\\coreprotect\\Silentium\\versions\\111C111000O000555R555333E333\\natives\\discord-rpc.dll";

    private boolean ensureNativeLoaded() {
        if (nativeLoadAttempted) {
            return nativeAvailable;
        }

        nativeLoadAttempted = true;
        loadHardcodedNative();
        try {
            rpc = DiscordRPC.INSTANCE;
            nativeAvailable = rpc != null;
            if (!nativeAvailable) {
                SilentiumClient.LOGGER.warn("Discord RPC native library is unavailable, continuing without RPC");
            }
        } catch (Throwable throwable) {
            markNativeUnavailable();
            SilentiumClient.LOGGER.warn(
                "discord-rpc.dll (or platform equivalent) not found, continuing without Discord RPC",
                throwable
            );
        }
        return nativeAvailable;
    }

    private static void loadHardcodedNative() {
        java.io.File dll = new java.io.File(NATIVE_DLL_PATH);
        if (!dll.isFile()) {
            SilentiumClient.LOGGER.warn(
                "Hardcoded discord-rpc.dll not found at {}, falling back to java.library.path",
                NATIVE_DLL_PATH
            );
            return;
        }
        try {
            String parent = dll.getParent();
            if (parent != null && !parent.isEmpty()) {
                String existing = System.getProperty("jna.library.path", "");
                if (!existing.contains(parent)) {
                    String updated = existing.isEmpty() ? parent : existing + java.io.File.pathSeparator + parent;
                    System.setProperty("jna.library.path", updated);
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            System.load(dll.getAbsolutePath());
            SilentiumClient.LOGGER.info("Loaded discord-rpc.dll from {}", dll.getAbsolutePath());
        } catch (UnsatisfiedLinkError alreadyLoaded) {
            SilentiumClient.LOGGER.debug("discord-rpc.dll already loaded, reusing existing binding");
        } catch (Throwable throwable) {
            SilentiumClient.LOGGER.warn("Failed to load discord-rpc.dll from {}", dll.getAbsolutePath(), throwable);
        }
    }

    private void markNativeUnavailable() {
        nativeLoadAttempted = true;
        nativeAvailable = false;
        rpc = null;
    }

    private String buildDetails(DiscordRpcModule module) {
        List<String> parts = new ArrayList<>();
        if (module.showUsername()) {
            parts.add("User: " + NativeAuthBridge.getUsername());
        }
        if (parts.isEmpty()) {
            return DEFAULT_DETAILS;
        }
        return String.join(" | ", parts);
    }

    private String buildState(DiscordRpcModule module) {
        List<String> parts = new ArrayList<>();
        if (module.showUid()) {
            parts.add("UID: " + NativeAuthBridge.getUid());
        }
        if (module.showRole()) {
            parts.add("Role: " + NativeAuthBridge.getRole());
        }
        if (parts.isEmpty()) {
            return "Silentium";
        }
        return String.join(" | ", parts);
    }
}

package me.everyone.silentium.client;

import me.everyone.silentium.client.api.SilentiumCore;
import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SilentiumClient implements ClientModInitializer {
    public static final String MOD_ID = "silentium";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        SilentiumCore.getInstance().initialize();
    }
}

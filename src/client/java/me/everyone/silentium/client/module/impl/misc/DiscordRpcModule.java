package me.everyone.silentium.client.module.impl.misc;

import me.everyone.silentium.client.api.discord.DiscordRpcManager;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;

@ModuleAdd(
    name = "DiscordRpc",
    description = "Shows Silentium status in Discord Rich Presence",
    category = Category.MISC,
    enabled = true
)
public final class DiscordRpcModule extends Module {
    private final BooleanSetting showUsername = addSetting(new BooleanSetting(
        "ShowUsername",
        "Show the authenticated username in Discord RPC",
        true
    ));
    private final BooleanSetting showUid = addSetting(new BooleanSetting(
        "ShowUid",
        "Show the authenticated uid in Discord RPC",
        true
    ));
    private final BooleanSetting showRole = addSetting(new BooleanSetting(
        "ShowRole",
        "Show the authenticated role in Discord RPC",
        false
    ));


    @EventHandler
    private void onTick(TickEvent event) {
        DiscordRpcManager.getInstance().tick(this);
    }

    @Override
    protected void onDisable() {
        DiscordRpcManager.getInstance().stop();
    }

    public boolean showUsername() {
        return showUsername.getValue();
    }

    public boolean showUid() {
        return showUid.getValue();
    }

    public boolean showRole() {
        return showRole.getValue();
    }
}

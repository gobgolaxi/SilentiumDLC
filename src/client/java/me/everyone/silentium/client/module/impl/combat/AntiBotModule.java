package me.everyone.silentium.client.module.impl.combat;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.api.fakeplayer.FakePlayerManager;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

@ModuleAdd(
    name = "AntiBot",
    description = "Removes anti-cheat bots from combat logic",
    category = Category.COMBAT
)
public final class AntiBotModule extends Module {
    private static AntiBotModule instance;
    private static final List<Entity> BOTS = new ArrayList<>();

    private final ModeSetting mode = addSetting(new ModeSetting(
        "Mode",
        "Bot detection mode",
        "ReallyWorld",
        List.of("ReallyWorld", "Matrix", "LonyGrief", "CakeWorld")
    ));

    public AntiBotModule() {
        
        instance = this;
    }

    @Override
    protected void onEnable() {
        BOTS.clear();
    }

    @Override
    protected void onDisable() {
        BOTS.clear();
    }

    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        if (client.player == null || client.world == null) {
            return;
        }

        String currentMode = mode.getValue();

        for (Entity entity : client.world.getEntities()) {
            if (entity == client.player) {
                continue;
            }
            if (FakePlayerManager.isFake(entity)) {
                BOTS.remove(entity);
                continue;
            }

            boolean isBot;
            if ("CakeWorld".equals(currentMode)) {
                isBot = isCakeWorldBot(client.player, entity);
            } else if (entity instanceof PlayerEntity player) {
                isBot = switch (currentMode) {
                    case "ReallyWorld" -> isReallyWorldBot(player);
                    case "Matrix" -> isMatrixBot(player);
                    case "LonyGrief" -> isLonyGriefBot(player);
                    default -> false;
                };
            } else {
                isBot = false;
            }

            if (isBot) {
                if (!BOTS.contains(entity)) {
                    BOTS.add(entity);
                }
            } else {
                BOTS.remove(entity);
            }
        }

        BOTS.removeIf(bot -> bot.isRemoved() || bot.getWorld() != client.world);
    }

    private boolean isReallyWorldBot(PlayerEntity player) {
        boolean hasValidArmor = player.getInventory().armor.stream().allMatch(armorItem ->
            armorItem.getItem() != Items.AIR && armorItem.isEnchantable() && !armorItem.isDamaged()
        );

        boolean hasValidEquipment = player.getOffHandStack().getItem() == Items.AIR
            && player.getInventory().armor.stream().anyMatch(armorItem ->
                armorItem.getItem() == Items.LEATHER_BOOTS
                    || armorItem.getItem() == Items.LEATHER_LEGGINGS
                    || armorItem.getItem() == Items.LEATHER_CHESTPLATE
                    || armorItem.getItem() == Items.LEATHER_HELMET
                    || armorItem.getItem() == Items.IRON_BOOTS
                    || armorItem.getItem() == Items.IRON_LEGGINGS
                    || armorItem.getItem() == Items.IRON_CHESTPLATE
                    || armorItem.getItem() == Items.IRON_HELMET
            );

        boolean hasFullFood = player.getHungerManager().getFoodLevel() == 20;
        return hasValidArmor && hasValidEquipment && hasFullFood;
    }

    private boolean isMatrixBot(PlayerEntity player) {
        UUID offlineUuid = UUID.nameUUIDFromBytes(
            ("OfflinePlayer:" + player.getName().getString()).getBytes(StandardCharsets.UTF_8)
        );

        return player.isAlive() && !BOTS.contains(player) && !player.getUuid().equals(offlineUuid);
    }

    private boolean isLonyGriefBot(PlayerEntity player) {
        String playerName = player.getDisplayName().getString().trim();
        String[] nameParts = playerName.split("\\s+");
        return nameParts.length == 1 && !playerName.contains("?");
    }

    private boolean isCakeWorldBot(PlayerEntity self, Entity entity) {
        if (self == null || entity == self) {
            return false;
        }
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (!living.isInvisible()) {
            return false;
        }
        if (living.getY() <= self.getY()) {
            return false;
        }
        return hasNoArmor(living) && hasEmptyHands(living);
    }

    private boolean hasNoArmor(LivingEntity entity) {
        for (ItemStack stack : entity.getArmorItems()) {
            if (stack != null && stack.getItem() != Items.AIR) {
                return false;
            }
        }
        return true;
    }

    private boolean hasEmptyHands(LivingEntity entity) {
        return entity.getMainHandStack().isEmpty() && entity.getOffHandStack().isEmpty();
    }

    public static boolean isBot(Entity entity) {
        return instance != null && instance.isEnabled() && BOTS.contains(entity);
    }

    public static List<Entity> getBots() {
        return new ArrayList<>(BOTS);
    }
}

package me.everyone.silentium.client.module.impl.render;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import me.everyone.silentium.client.SilentiumClient;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import net.minecraft.util.Identifier;

@ModuleAdd(
    name = "ItemReplacer",
    description = "Replaces sword models with custom weapons",
    category = Category.VISUALS
)
public final class ItemReplacerModule extends Module {
    private static final Map<String, String> MODELS = new HashMap<>();

    static {
        MODELS.put("Pheonix Grace", "pheonixgrace");
        MODELS.put("Abominable Great Saber", "abominablegreatsaber");
        MODELS.put("Abominable Blade", "abominableblade");
        MODELS.put("Abominable Scythe", "abominablescythe");
        MODELS.put("Acidic Cleaver", "aciddemon");
        MODELS.put("Amethyst Shuriken", "amethyst_shuriken");
        MODELS.put("Ancient Royal Great Sword", "ancient_royal_great_sword");
        MODELS.put("Aquatic Sacred Blade", "aquantic_sacred_blade");
        MODELS.put("Ocean's Rage", "aquantictrident");
        MODELS.put("Ashura's Blade", "ashura_blade");
        MODELS.put("Blood Edge", "bloodedge");
        MODELS.put("Bloody Death", "bloodydeath");
        MODELS.put("Carian Knight's Sword", "cariansword");
        MODELS.put("Chrono Blade", "chrono_blade");
        MODELS.put("Corrupted Mythic Blade", "corruptedmythicblade");
        MODELS.put("Creation Splitter", "creationsplitter");
        MODELS.put("Crescent Rose", "crescentrose");
        MODELS.put("Cyber Katana", "cyberkatana");
        MODELS.put("Cyber Mantis Blade", "cybermantisblade");
        MODELS.put("Cybernetic Katana", "cybernetickatana");
        MODELS.put("Cybernetic Knife", "cyberneticknife");
        MODELS.put("Cybernetic Chainsaw Blade", "cyberneticsawblade");
        MODELS.put("Cyber Sword", "cybersword");
        MODELS.put("Dainsleif", "dainsleif");
        MODELS.put("Dark Blade", "dark_blade");
        MODELS.put("Dark Cleaver", "dark_cleaver");
        MODELS.put("Death Knight's Dagger", "death_knight_dagger");
        MODELS.put("Death Knight's Sword", "death_knight_sword");
        MODELS.put("Demigod's Unholy Halberd", "demigodsunholyhalberd");
        MODELS.put("Demigod's Unholy Blade", "demigodsunholyblade");
        MODELS.put("Demonic Blade", "demonicblade");
        MODELS.put("Demonic Cleaver", "demoniccleaver");
        MODELS.put("Demon Lord's Great Axe", "demonlordsgreataxe");
        MODELS.put("Demon Lord's Sword", "demonlordsword");
        MODELS.put("Divine Justice", "divine_justice");
        MODELS.put("Divine Reaper", "divine_reaper");
        MODELS.put("Divine Punisher", "divinepunisher");
        MODELS.put("Divine Axe Rhitta", "divineaxerhitta");
        MODELS.put("Dragon Slaying blade", "dragonslayingblade");
        MODELS.put("Edge Of The Astral Plane", "edgeoftheastralplane");
        MODELS.put("Epic Sword", "epicsword");
        MODELS.put("Estoc", "estoc");
        MODELS.put("Fallen God's Spear", "fallengodspear");
        MODELS.put("Fallen God's Sword", "fallengodsword");
        MODELS.put("Floral Longsword", "floral_longsword");
        MODELS.put("Floral Sabre", "floral_sabre");
        MODELS.put("Forest Guardian's Glaive", "forest_guardian_glaive");
        MODELS.put("Frost Axe", "frostaxe");
        MODELS.put("Frost Blade", "frostblade");
        MODELS.put("Frost Scythe", "frostscythe");
        MODELS.put("Wraith Scythe", "greenscythe");
        MODELS.put("Hero Sword", "herosword");
        MODELS.put("Holy Moonlight Sword", "holymoonlightsword");
        MODELS.put("Hornet's Needle", "hornetsneedle");
        MODELS.put("Jade Halberd", "jadehalberd");
        MODELS.put("Katana", "katana");
        MODELS.put("Legendary Sword", "legendarysword");
        MODELS.put("Longsword", "longsword");
        MODELS.put("Masamune", "masamune");
        MODELS.put("Mjolnir", "mjolnir");
        MODELS.put("Molten Blade", "moltenblade");
        MODELS.put("Molten Sword", "moltensword");
        MODELS.put("Muramasa", "muramasa");
        MODELS.put("Mystical Spellblade", "mysticalspellblade");
        MODELS.put("Mythic Blade", "mythicblade");
        MODELS.put("Partisan", "partisan");
        MODELS.put("Pharaoh's Treasure", "pharaohs_treasure");
        MODELS.put("Power Fuse Hammer", "powerfusehammer");
        MODELS.put("Power Fuse Sword", "powerfusesword");
        MODELS.put("Rivers Of Blood", "riversofblood");
        MODELS.put("Royal Chakram", "royalchakram");
        MODELS.put("Royal Rapier", "royalrapier");
        MODELS.put("Sabre", "sabre");
        MODELS.put("Sculk Cleaver", "sculkcleaver");
        MODELS.put("Scissor Blade", "scissorblade");
        MODELS.put("Sculk Scythe", "sculkscythe");
        MODELS.put("Sculk Sword", "sculksword");
        MODELS.put("Silverine Blade", "silverine_blade");
        MODELS.put("Sentinel's Will", "sentinels_will");
        MODELS.put("Soul Devourer", "soul_devourer");
        MODELS.put("Soul Collector", "soul_collector");
        MODELS.put("Soul Edge", "souledge");
        MODELS.put("Soul Claws", "soulclaws");
        MODELS.put("Steel Sword", "steelsword");
        MODELS.put("Soul Harvester", "soulharvester");
        MODELS.put("Tengen's Blade", "tengensblade");
        MODELS.put("Stop Sign", "stop_sign");
        MODELS.put("Sunbreak", "sunbreak");
        MODELS.put("Thunder Bringer", "thunderbringer");
        MODELS.put("Terra Blade", "terrablade");
        MODELS.put("Thousand Demon Daggers", "thousanddemondaggers");
        MODELS.put("Yoru", "yoru");
        MODELS.put("Plague Longsword", "toxic_longsword");
        MODELS.put("Vampiric Needle", "vampiricneedle");
        MODELS.put("Wakizashi", "wakizashi");
        MODELS.put("Whisperwind", "whisperwind");
        MODELS.put("Wickpiercer", "wickpiercer");
        MODELS.put("Thunderbrand", "thunderbrand");
        MODELS.put("Watcher Claymore", "watcher_claymore");
        MODELS.put("Watching Warglaive", "watching_warglaive");
        MODELS.put("Waxweaver", "waxweaver");
        MODELS.put("Star's Edge", "stars_edge");
        MODELS.put("Storm Bringer", "stormbringer");
        MODELS.put("Storm's Edge", "storms_edge");
        MODELS.put("Ribbon Cleaver", "ribboncleaver");
        MODELS.put("Righteous Relic", "righteous_relic");
        MODELS.put("Soulrender", "soulrender");
        MODELS.put("Soul Stealer", "soulstealer");
        MODELS.put("Enigma", "enigma");
        MODELS.put("Hearthflame", "hearthflame");
        MODELS.put("Icewhisper", "icewhisper");
        MODELS.put("Magi Scythe", "magiscythe");
        MODELS.put("Arcanethyst", "arcanethyst");
        MODELS.put("Awakened Lichblade", "awakened_lichblade");
        MODELS.put("Bramblethorn", "bramblethorn");
        MODELS.put("Brimstone Claymore", "brimstone_claymore");
        MODELS.put("Emberblade", "emberblade");
        MODELS.put("True Excalibur", "excalibur");
        MODELS.put("Requiem of the Ninth Abyss", "requiem_of_hell");
    }

    private static final List<String> WEAPONS = List.copyOf(MODELS.keySet().stream().sorted().toList());

    private final BooleanSetting selfOnly = addSetting(new BooleanSetting(
            "Self Only",
            "Only replace swords on yourself",
            false
    ));
    private final ModeSetting weapon = addSetting(new ModeSetting(
            "Weapon",
            "Selected weapon model",
            WEAPONS.getFirst(),
            WEAPONS
    ));


    public boolean isSelfOnly() {
        return selfOnly.getValue();
    }

    public String getSelectedWeapon() {
        return weapon.getValue();
    }

    public Identifier getSelectedWeaponModel() {
        String model = MODELS.getOrDefault(weapon.getValue(), "katana");
        return Identifier.of(SilentiumClient.MOD_ID, model);
    }
}
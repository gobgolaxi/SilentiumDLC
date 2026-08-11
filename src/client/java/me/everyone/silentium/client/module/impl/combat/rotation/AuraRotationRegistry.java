package me.everyone.silentium.client.module.impl.combat.rotation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import me.everyone.silentium.client.module.impl.combat.rotation.impl.CakeWorldRotation;
import me.everyone.silentium.client.module.impl.combat.rotation.impl.NoneRotation;
import me.everyone.silentium.client.module.impl.combat.rotation.impl.Sloth2Rotation;
import me.everyone.silentium.client.module.impl.combat.rotation.impl.SlothRotation;
import me.everyone.silentium.client.module.impl.combat.rotation.impl.SpookyRotation;
import me.everyone.silentium.client.module.impl.combat.rotation.impl.StealRotation;
import me.everyone.silentium.client.module.impl.combat.rotation.impl.VanillaRotation;

public final class AuraRotationRegistry {
    private final Map<String, AuraRotation> rotations = new LinkedHashMap<>();

    public AuraRotationRegistry() {
        register(new VanillaRotation());
        register(new CakeWorldRotation());
        register(new SpookyRotation());
        register(new SlothRotation());
        register(new Sloth2Rotation());
        register(new StealRotation());
        register(new NoneRotation());
    }

    public void register(AuraRotation rotation) {
        rotations.put(rotation.getName(), rotation);
    }

    public AuraRotation get(String name) {
        AuraRotation rotation = rotations.get(name);
        return rotation != null ? rotation : rotations.getOrDefault("Vanilla", new VanillaRotation());
    }

    public List<String> getRotationNames() {
        return Collections.unmodifiableList(new ArrayList<>(rotations.keySet()));
    }

    public void resetAll() {
        rotations.values().forEach(AuraRotation::reset);
    }
}

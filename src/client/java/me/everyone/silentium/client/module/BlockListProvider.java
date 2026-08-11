package me.everyone.silentium.client.module;

import java.util.List;
import net.minecraft.util.Identifier;

public interface BlockListProvider {
    boolean addTrackedBlock(Identifier id);

    boolean removeTrackedBlock(Identifier id);

    void clearTrackedBlocks();

    List<Identifier> getTrackedBlocks();
}

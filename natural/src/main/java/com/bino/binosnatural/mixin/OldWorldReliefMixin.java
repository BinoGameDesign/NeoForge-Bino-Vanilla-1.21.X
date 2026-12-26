package com.bino.binosnatural.mixin;

import com.bino.binosnatural.Relief;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.WorldDataConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

// O jogo liga sozinho todo datapack novo, tambem em mundo que ja existe. O relevo so pode ligar em mundo novo (initMode).
@Mixin(MinecraftServer.class)
public abstract class OldWorldReliefMixin {
    @ModifyVariable(method = "configurePackRepository", at = @At("HEAD"), argsOnly = true, require = 1)
    private static WorldDataConfiguration binosnatural$keepOldRelief(WorldDataConfiguration saved, PackRepository packs, WorldDataConfiguration same, boolean initMode, boolean safeMode) {
        return initMode ? saved : new WorldDataConfiguration(Relief.keepOld(saved.dataPacks()), saved.enabledFeatures());
    }
}

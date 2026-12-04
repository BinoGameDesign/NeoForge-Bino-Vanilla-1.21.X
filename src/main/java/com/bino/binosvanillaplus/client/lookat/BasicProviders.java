package com.bino.binosvanillaplus.client.lookat;

import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

// Informacoes basicas. Cada classe interna e' um provider independente.
public class BasicProviders {

    // Ferramenta ideal + se a que voce segura serve + dureza
    public static class Tool implements LookAtProvider {
        @Override
        public void appendBlock(LookAtInfo info, Level level, BlockPos pos, BlockState state, LocalPlayer player) {
            float hardness = state.getDestroySpeed(level, pos);
            if (hardness < 0) {
                info.line(Component.translatable("lookat.binosvanillaplus.unbreakable").withStyle(ChatFormatting.RED));
                return;
            }
            String tool = null;
            if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) tool = "pickaxe";
            else if (state.is(BlockTags.MINEABLE_WITH_AXE)) tool = "axe";
            else if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) tool = "shovel";
            else if (state.is(BlockTags.MINEABLE_WITH_HOE)) tool = "hoe";
            if (tool != null) {
                boolean ok = !state.requiresCorrectToolForDrops() || player.getMainHandItem().isCorrectToolForDrops(state);
                info.line(Component.translatable("lookat.binosvanillaplus.tool",
                                Component.translatable("lookat.binosvanillaplus.tool." + tool))
                        .withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED));
            }
            info.line(Component.translatable("lookat.binosvanillaplus.hardness",
                    String.format(Locale.ROOT, "%.1f", hardness)).withStyle(ChatFormatting.GRAY));
        }
    }

    // Plantacoes: usa a propriedade "age" do bloco
    public static class Crop implements LookAtProvider {
        @Override
        public void appendBlock(LookAtInfo info, Level level, BlockPos pos, BlockState state, LocalPlayer player) {
            for (Property<?> p : state.getProperties()) {
                if (p instanceof IntegerProperty ip && ip.getName().equals("age")) {
                    int max = ip.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(1);
                    int pct = Math.round(100f * state.getValue(ip) / max);
                    info.line(Component.translatable("lookat.binosvanillaplus.growth", pct)
                            .withStyle(pct >= 100 ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
                    return;
                }
            }
        }
    }

    // Vida de seres vivos
    public static class Health implements LookAtProvider {
        @Override
        public void appendEntity(LookAtInfo info, Level level, Entity entity, LocalPlayer player) {
            if (entity instanceof LivingEntity living) {
                info.health = living.getHealth();
                info.maxHealth = living.getMaxHealth();   // (01/12) o painel desenha os coracoes e o numero
            }
        }
    }

    // (01/12) aliado / inimigo / hostil (faccoes)
    public static class Relation implements LookAtProvider {
        @Override
        public void appendEntity(LookAtInfo info, Level level, Entity entity, LocalPlayer player) {
            if (!(entity instanceof LivingEntity) || entity == player) return;
            // FACTION-OFF (02/12, faccoes desligadas): aliado/inimigo voltam junto com as faccoes. Ver disabled/faction/LEIA-ME.md
            // FACTION-OFF var fp = com.bino.binosvanillaplus.faction.FactionData.get(player);
            // FACTION-OFF var fe = com.bino.binosvanillaplus.faction.FactionData.side(entity);
            // FACTION-OFF boolean sided = fp == com.bino.binosvanillaplus.faction.Faction.VILLAGER || fp == com.bino.binosvanillaplus.faction.Faction.PILLAGER;
            // FACTION-OFF boolean eSided = fe == com.bino.binosvanillaplus.faction.Faction.VILLAGER || fe == com.bino.binosvanillaplus.faction.Faction.PILLAGER;
            // FACTION-OFF if (sided && eSided && fp == fe) info.line(Component.translatable("lookat.binosvanillaplus.ally").withStyle(ChatFormatting.GREEN));
            // FACTION-OFF else if (sided && eSided) info.line(Component.translatable("lookat.binosvanillaplus.enemy").withStyle(ChatFormatting.RED));
            // FACTION-OFF else
            if (entity instanceof net.minecraft.world.entity.monster.Enemy) info.line(Component.translatable("lookat.binosvanillaplus.hostile").withStyle(ChatFormatting.RED));
        }
    }

    // (04/12) linhas de outros mods sem depender deles: se a entidade tiver um metodo publico
    // "List<Component> binosLookAtLines(Player)", as linhas que ele devolver entram no painel (ex.: renas do Christmas+)
    public static class Hooked implements LookAtProvider {
        private static final java.util.Map<Class<?>, java.util.Optional<java.lang.reflect.Method>> CACHE = new java.util.HashMap<>();

        @Override
        public void appendEntity(LookAtInfo info, Level level, Entity entity, LocalPlayer player) {
            var m = CACHE.computeIfAbsent(entity.getClass(), c -> {
                try { return java.util.Optional.of(c.getMethod("binosLookAtLines", net.minecraft.world.entity.player.Player.class)); }
                catch (NoSuchMethodException ex) { return java.util.Optional.empty(); }
            });
            if (m.isEmpty()) return;
            try {
                if (m.get().invoke(entity, player) instanceof java.util.List<?> l)
                    for (Object o : l) if (o instanceof Component c) info.line(c);
            } catch (Exception ignored) { }
        }
    }

    // (01/12) villagers: profissao, nivel de troca, dormindo, filhote
    public static class Villager implements LookAtProvider {
        @Override
        public void appendEntity(LookAtInfo info, Level level, Entity entity, LocalPlayer player) {
            if (!(entity instanceof net.minecraft.world.entity.npc.VillagerDataHolder v)) return;
            var data = v.getVillagerData();
            var prof = data.getProfession();
            if (prof != net.minecraft.world.entity.npc.VillagerProfession.NONE) {
                Component name = Component.translatable("entity.minecraft.villager." + prof.name());
                info.line(Component.translatable("lookat.binosvanillaplus.villager.job", name,
                        Component.translatable("merchant.level." + data.getLevel())).withStyle(ChatFormatting.YELLOW));
            } else info.line(Component.translatable("lookat.binosvanillaplus.villager.nojob").withStyle(ChatFormatting.GRAY));
            if (entity instanceof LivingEntity le && le.isSleeping())
                info.line(Component.translatable("lookat.binosvanillaplus.villager.sleeping").withStyle(ChatFormatting.AQUA));
            if (entity instanceof net.minecraft.world.entity.AgeableMob am && am.isBaby())
                info.line(Component.translatable("lookat.binosvanillaplus.villager.baby").withStyle(ChatFormatting.GRAY));
        }
    }

    // Caldeirao com leite: fase do cozimento, tempo restante, se falta fogo/leite
    public static class MilkCauldron implements LookAtProvider {
        @Override
        public void appendBlock(LookAtInfo info, Level level, BlockPos pos, BlockState state, LocalPlayer player) {
            if (state.getBlock() instanceof com.bino.binosvanillaplus.block.custom.MilkCauldronBlock)
                for (Component c : com.bino.binosvanillaplus.block.custom.MilkCauldronBlock.describe(state, level, pos)) info.line(c);
        }
    }
}

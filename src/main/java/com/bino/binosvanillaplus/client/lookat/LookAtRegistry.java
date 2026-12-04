package com.bino.binosvanillaplus.client.lookat;

import java.util.ArrayList;
import java.util.List;

public class LookAtRegistry {
    public static final List<LookAtProvider> PROVIDERS = new ArrayList<>();

    static {
        PROVIDERS.add(new BasicProviders.Tool());
        PROVIDERS.add(new BasicProviders.Crop());
        PROVIDERS.add(new BasicProviders.MilkCauldron());
        PROVIDERS.add(new com.bino.binosvanillaplus.client.leveling.LevelClient.Provider());   // nivel do mob
        PROVIDERS.add(new BasicProviders.Health());
        PROVIDERS.add(new BasicProviders.Relation());   // (01/12)
        PROVIDERS.add(new BasicProviders.Villager());   // (01/12)
        PROVIDERS.add(new BasicProviders.Hooked());     // (04/12) linhas de outros mods (renas do Christmas+)
    }
}

package dev.danya.behindtheglass;

import dev.danya.behindtheglass.entity.Grip;
import dev.danya.behindtheglass.haunt.HauntCommands;
import dev.danya.behindtheglass.haunt.HauntDirector;
import dev.danya.behindtheglass.haunt.Noises;
import dev.danya.behindtheglass.home.HomeTracker;
import dev.danya.behindtheglass.net.ModNetwork;
import dev.danya.behindtheglass.voice.VoiceMemory;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

@Mod(BehindTheGlass.MOD_ID)
public class BehindTheGlass {
    public static final String MOD_ID = "behindtheglass";

    public BehindTheGlass(IEventBus modBus, ModContainer container) {
        ModRegistry.register(modBus);
        modBus.addListener(ModNetwork::register);
        container.registerConfig(ModConfig.Type.COMMON, HauntConfig.SPEC);

        HomeTracker.register(NeoForge.EVENT_BUS);
        HauntDirector.register(NeoForge.EVENT_BUS);
        Grip.register(NeoForge.EVENT_BUS);
        VoiceMemory.register(NeoForge.EVENT_BUS);
        Noises.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(HauntCommands::register);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}

package dev.danya.behindtheglass.client;

import dev.danya.behindtheglass.BehindTheGlass;
import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.client.model.BentGeometry;
import dev.danya.behindtheglass.client.model.BentModel;
import dev.danya.behindtheglass.client.model.GallowsGeometry;
import dev.danya.behindtheglass.client.model.GallowsModel;
import dev.danya.behindtheglass.client.model.KnockerGeometry;
import dev.danya.behindtheglass.client.model.KnockerModel;
import dev.danya.behindtheglass.client.model.ListenerGeometry;
import dev.danya.behindtheglass.client.model.ListenerModel;
import dev.danya.behindtheglass.client.model.MaulerGeometry;
import dev.danya.behindtheglass.client.model.MaulerModel;
import dev.danya.behindtheglass.client.model.RipperGeometry;
import dev.danya.behindtheglass.client.model.RipperModel;
import dev.danya.behindtheglass.client.model.SnatcherGeometry;
import dev.danya.behindtheglass.client.model.SnatcherModel;
import dev.danya.behindtheglass.client.model.TenantGeometry;
import dev.danya.behindtheglass.client.model.TenantModel;
import dev.danya.behindtheglass.client.render.HauntRenderer;
import dev.danya.behindtheglass.client.render.MimicRenderer;
import dev.danya.behindtheglass.client.render.SnatcherRenderer;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = BehindTheGlass.MOD_ID, dist = Dist.CLIENT)
public class BehindTheGlassClient {
    private static final ModelLayerLocation TENANT = new ModelLayerLocation(BehindTheGlass.id("tenant"), "main");
    private static final ModelLayerLocation BENT = new ModelLayerLocation(BehindTheGlass.id("bent"), "main");
    private static final ModelLayerLocation KNOCKER = new ModelLayerLocation(BehindTheGlass.id("knocker"), "main");
    private static final ModelLayerLocation RIPPER = new ModelLayerLocation(BehindTheGlass.id("ripper"), "main");
    private static final ModelLayerLocation MAULER = new ModelLayerLocation(BehindTheGlass.id("mauler"), "main");
    private static final ModelLayerLocation SNATCHER = new ModelLayerLocation(BehindTheGlass.id("snatcher"), "main");
    private static final ModelLayerLocation LISTENER = new ModelLayerLocation(BehindTheGlass.id("listener"), "main");
    private static final ModelLayerLocation GALLOWS = new ModelLayerLocation(BehindTheGlass.id("gallows"), "main");

    public BehindTheGlassClient(IEventBus modBus, ModContainer container) {
        modBus.addListener(BehindTheGlassClient::layers);
        modBus.addListener(BehindTheGlassClient::renderers);
        ScareClient.register(NeoForge.EVENT_BUS);
        SilenceClient.register(NeoForge.EVENT_BUS);
        MapGhosts.register(NeoForge.EVENT_BUS);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }

    private static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(TENANT, TenantGeometry::create);
        event.registerLayerDefinition(BENT, BentGeometry::create);
        event.registerLayerDefinition(KNOCKER, KnockerGeometry::create);
        event.registerLayerDefinition(RIPPER, RipperGeometry::create);
        event.registerLayerDefinition(MAULER, MaulerGeometry::create);
        event.registerLayerDefinition(SNATCHER, SnatcherGeometry::create);
        event.registerLayerDefinition(LISTENER, ListenerGeometry::create);
        event.registerLayerDefinition(GALLOWS, GallowsGeometry::create);
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModRegistry.TENANT.get(), context -> new HauntRenderer<>(context, new TenantModel(context.bakeLayer(TENANT)), "tenant", 0.4F));
        event.registerEntityRenderer(ModRegistry.MIMIC.get(), context -> new MimicRenderer(context, new TenantModel(context.bakeLayer(TENANT))));
        event.registerEntityRenderer(ModRegistry.BENT.get(), context -> new HauntRenderer<>(context, new BentModel(context.bakeLayer(BENT)), "bent", 0.8F));
        event.registerEntityRenderer(ModRegistry.KNOCKER.get(), context -> new HauntRenderer<>(context, new KnockerModel(context.bakeLayer(KNOCKER)), "knocker", 0.9F));
        event.registerEntityRenderer(ModRegistry.RIPPER.get(), context -> new HauntRenderer<>(context, new RipperModel(context.bakeLayer(RIPPER)), "ripper", 0.8F));
        event.registerEntityRenderer(ModRegistry.MAULER.get(), context -> new HauntRenderer<>(context, new MaulerModel(context.bakeLayer(MAULER)), "mauler", 1.0F));
        event.registerEntityRenderer(ModRegistry.SNATCHER.get(), context -> new SnatcherRenderer(context, new SnatcherModel(context.bakeLayer(SNATCHER))));
        event.registerEntityRenderer(ModRegistry.LISTENER.get(), context -> new HauntRenderer<>(context, new ListenerModel(context.bakeLayer(LISTENER)), "listener", 0.4F));
        event.registerEntityRenderer(ModRegistry.GALLOWS.get(), context -> new HauntRenderer<>(context, new GallowsModel(context.bakeLayer(GALLOWS)), "gallows", 0, 16 / GallowsModel.UNITS_PER_BLOCK));
    }
}

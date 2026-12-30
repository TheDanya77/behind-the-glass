package dev.danya.behindtheglass;

import dev.danya.behindtheglass.entity.BentEntity;
import dev.danya.behindtheglass.entity.GallowsEntity;
import dev.danya.behindtheglass.entity.KnockerEntity;
import dev.danya.behindtheglass.entity.ListenerEntity;
import dev.danya.behindtheglass.entity.MaulerEntity;
import dev.danya.behindtheglass.entity.MimicEntity;
import dev.danya.behindtheglass.entity.RipperEntity;
import dev.danya.behindtheglass.entity.SnatcherEntity;
import dev.danya.behindtheglass.entity.TenantEntity;
import dev.danya.behindtheglass.item.DiaryItem;
import dev.danya.behindtheglass.item.EyeAltarBlock;
import dev.danya.behindtheglass.item.GlassWardBlock;
import dev.danya.behindtheglass.item.HunterSword;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModRegistry {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, BehindTheGlass.MOD_ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, BehindTheGlass.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, BehindTheGlass.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BehindTheGlass.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(BehindTheGlass.MOD_ID);

    private static final DeferredRegister<PoiType> POIS = DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, BehindTheGlass.MOD_ID);

    // An open door leaves 13/16 of a block, off centre. Paths go through the middle, so anything wider than
    // 0.62 hangs on the panel. The models are bigger: they stoop, and getPickRadius() makes them easier to hit.
    public static final DeferredHolder<EntityType<?>, EntityType<TenantEntity>> TENANT = ENTITIES.register("tenant",
            () -> EntityType.Builder.of(TenantEntity::new, MobCategory.MONSTER).sized(0.6F, 1.95F).eyeHeight(1.8F)
                    .clientTrackingRange(10).updateInterval(1).build("tenant"));
    public static final DeferredHolder<EntityType<?>, EntityType<BentEntity>> BENT = ENTITIES.register("bent",
            () -> EntityType.Builder.of(BentEntity::new, MobCategory.MONSTER).sized(0.6F, 0.95F).eyeHeight(0.6F)
                    .clientTrackingRange(10).updateInterval(1).build("bent"));
    public static final DeferredHolder<EntityType<?>, EntityType<KnockerEntity>> KNOCKER = ENTITIES.register("knocker",
            () -> EntityType.Builder.of(KnockerEntity::new, MobCategory.MONSTER).sized(0.6F, 1.95F).eyeHeight(1.6F)
                    .clientTrackingRange(10).updateInterval(1).build("knocker"));
    public static final DeferredHolder<EntityType<?>, EntityType<RipperEntity>> RIPPER = ENTITIES.register("ripper",
            () -> EntityType.Builder.of(RipperEntity::new, MobCategory.MONSTER).sized(0.6F, 0.95F).eyeHeight(0.6F)
                    .clientTrackingRange(10).updateInterval(1).build("ripper"));
    public static final DeferredHolder<EntityType<?>, EntityType<MaulerEntity>> MAULER = ENTITIES.register("mauler",
            () -> EntityType.Builder.<MaulerEntity>of(MaulerEntity::new, MobCategory.MONSTER).sized(0.6F, 1.95F).eyeHeight(1.7F)
                    .clientTrackingRange(10).updateInterval(1).build("mauler"));
    public static final DeferredHolder<EntityType<?>, EntityType<SnatcherEntity>> SNATCHER = ENTITIES.register("snatcher",
            () -> EntityType.Builder.of(SnatcherEntity::new, MobCategory.MONSTER).sized(0.6F, 1.95F).eyeHeight(1.6F)
                    .clientTrackingRange(10).updateInterval(1).build("snatcher"));
    public static final DeferredHolder<EntityType<?>, EntityType<ListenerEntity>> LISTENER = ENTITIES.register("listener",
            () -> EntityType.Builder.of(ListenerEntity::new, MobCategory.MONSTER).sized(0.6F, 1.95F).eyeHeight(1.7F)
                    .clientTrackingRange(10).updateInterval(1).build("listener"));
    public static final DeferredHolder<EntityType<?>, EntityType<MimicEntity>> MIMIC = ENTITIES.register("mimic",
            () -> EntityType.Builder.<MimicEntity>of(MimicEntity::new, MobCategory.MONSTER).sized(0.6F, 1.95F).eyeHeight(1.62F)
                    .clientTrackingRange(10).updateInterval(1).build("mimic"));
    /** The size is only a marker on the ground. The boxes that can be hit are parts of the entity. */
    public static final DeferredHolder<EntityType<?>, EntityType<GallowsEntity>> GALLOWS = ENTITIES.register("gallows",
            () -> EntityType.Builder.<GallowsEntity>of(GallowsEntity::new, MobCategory.MONSTER).sized(1.0F, 2.0F).eyeHeight(33.0F).fireImmune()
                    .clientTrackingRange(20).updateInterval(1).build("gallows"));

    public static final DeferredHolder<SoundEvent, SoundEvent> TAP_GLASS = sound("tap_glass");
    public static final DeferredHolder<SoundEvent, SoundEvent> GLASS_SQUEAK = sound("glass_squeak");
    public static final DeferredHolder<SoundEvent, SoundEvent> KNOCK_SOFT = sound("knock_soft");
    public static final DeferredHolder<SoundEvent, SoundEvent> KNOCK_HARD = sound("knock_hard");
    public static final DeferredHolder<SoundEvent, SoundEvent> DOOR_SLAM = sound("door_slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROOF_STEPS = sound("roof_steps");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCRATCH = sound("scratch");
    public static final DeferredHolder<SoundEvent, SoundEvent> WALL_SCRATCH = sound("wall_scratch");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM = sound("transform");
    public static final DeferredHolder<SoundEvent, SoundEvent> FOOTSTEP = sound("footstep");
    public static final DeferredHolder<SoundEvent, SoundEvent> STEPS_END = sound("steps_end");
    public static final DeferredHolder<SoundEvent, SoundEvent> TENANT_STEP = sound("tenant_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> BENT_STEP = sound("bent_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> RIPPER_STEP = sound("ripper_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> RIPPER_CALL = sound("ripper_call");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAULER_STEP = sound("mauler_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAULER_GROWL = sound("mauler_growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAULER_HOWL = sound("mauler_howl");
    public static final DeferredHolder<SoundEvent, SoundEvent> WING = sound("wing");
    public static final DeferredHolder<SoundEvent, SoundEvent> SNATCHER_CALL = sound("snatcher_call");
    public static final DeferredHolder<SoundEvent, SoundEvent> LISTENER_STEP = sound("listener_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> LISTENER_CLICK = sound("listener_click");
    public static final DeferredHolder<SoundEvent, SoundEvent> LISTENER_HEAR = sound("listener_hear");
    public static final DeferredHolder<SoundEvent, SoundEvent> GALLOWS_STEP = sound("gallows_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> GALLOWS_CALL = sound("gallows_call");
    public static final DeferredHolder<SoundEvent, SoundEvent> GALLOWS_REACH = sound("gallows_reach");
    public static final DeferredHolder<SoundEvent, SoundEvent> GALLOWS_GRAB = sound("gallows_grab");
    public static final DeferredHolder<SoundEvent, SoundEvent> GALLOWS_EAT = sound("gallows_eat");
    public static final DeferredHolder<SoundEvent, SoundEvent> GALLOWS_DEATH = sound("gallows_death");
    public static final DeferredHolder<SoundEvent, SoundEvent> BREATH = sound("breath");
    public static final DeferredHolder<SoundEvent, SoundEvent> WHISPER = sound("whisper");
    public static final DeferredHolder<SoundEvent, SoundEvent> BONE_CRACK = sound("bone_crack");
    public static final DeferredHolder<SoundEvent, SoundEvent> SKITTER = sound("skitter");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCREECH = sound("screech");
    public static final DeferredHolder<SoundEvent, SoundEvent> GROWL = sound("growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> RIBS_OPEN = sound("ribs_open");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCARE_TENANT = sound("scare_tenant");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCARE_BENT = sound("scare_bent");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCARE_KNOCKER = sound("scare_knocker");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCARE_RIPPER = sound("scare_ripper");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCARE_MAULER = sound("scare_mauler");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCARE_SNATCHER = sound("scare_snatcher");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCARE_LISTENER = sound("scare_listener");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCARE_GALLOWS = sound("scare_gallows");
    public static final DeferredHolder<SoundEvent, SoundEvent> STINGER = sound("stinger");
    public static final DeferredHolder<SoundEvent, SoundEvent> VANISH = sound("vanish");
    public static final DeferredHolder<SoundEvent, SoundEvent> HEARTBEAT = sound("heartbeat");

    public static final DeferredItem<Item> TENANT_EGG = ITEMS.register("tenant_spawn_egg",
            () -> new DeferredSpawnEggItem(TENANT, 0x8A8377, 0x17130F, new Item.Properties()));
    public static final DeferredItem<Item> BENT_EGG = ITEMS.register("bent_spawn_egg",
            () -> new DeferredSpawnEggItem(BENT, 0x8F7268, 0x5C120F, new Item.Properties()));
    public static final DeferredItem<Item> KNOCKER_EGG = ITEMS.register("knocker_spawn_egg",
            () -> new DeferredSpawnEggItem(KNOCKER, 0x6A6858, 0x55130F, new Item.Properties()));
    public static final DeferredItem<Item> RIPPER_EGG = ITEMS.register("ripper_spawn_egg",
            () -> new DeferredSpawnEggItem(RIPPER, 0x5D5654, 0x6E130E, new Item.Properties()));
    public static final DeferredItem<Item> MAULER_EGG = ITEMS.register("mauler_spawn_egg",
            () -> new DeferredSpawnEggItem(MAULER, 0x151517, 0xC81A14, new Item.Properties()));
    public static final DeferredItem<Item> SNATCHER_EGG = ITEMS.register("snatcher_spawn_egg",
            () -> new DeferredSpawnEggItem(SNATCHER, 0x4A4450, 0xC8323A, new Item.Properties()));
    public static final DeferredItem<Item> LISTENER_EGG = ITEMS.register("listener_spawn_egg",
            () -> new DeferredSpawnEggItem(LISTENER, 0xCFC4B4, 0x6D1A14, new Item.Properties()));
    public static final DeferredItem<Item> GALLOWS_EGG = ITEMS.register("gallows_spawn_egg",
            () -> new DeferredSpawnEggItem(GALLOWS, 0x2C2822, 0xE8C860, new Item.Properties()));

    public static final DeferredItem<Item> NIGHT_GLASS = ITEMS.registerSimpleItem("night_glass");
    public static final DeferredItem<Item> TORN_PAGE = ITEMS.registerSimpleItem("torn_page");
    public static final DeferredItem<Item> MAULER_CLAW = ITEMS.registerSimpleItem("mauler_claw");
    public static final DeferredItem<Item> WINDOWPANE = ITEMS.register("windowpane", () -> new HunterSword(HunterSword.Power.MARK, 3, -2.4F));
    public static final DeferredItem<Item> ROPECUTTER = ITEMS.register("ropecutter", () -> new HunterSword(HunterSword.Power.FREE, 3, -2.2F));
    public static final DeferredItem<Item> RED_CLAW = ITEMS.register("red_claw", () -> new HunterSword(HunterSword.Power.DRAIN, 6, -2.9F));
    public static final DeferredItem<Item> GLASS_EYE = ITEMS.registerSimpleItem("glass_eye", new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));
    public static final DeferredBlock<EyeAltarBlock> EYE_ALTAR = BLOCKS.registerBlock("eye_altar", EyeAltarBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE)
            .strength(4, 1200).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE).noOcclusion().lightLevel(state -> state.getValue(EyeAltarBlock.EYE) ? 5 : 0));
    public static final DeferredBlock<GlassWardBlock> GLASS_WARD = BLOCKS.registerBlock("glass_ward", GlassWardBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE)
            .strength(3, 1200).sound(SoundType.LANTERN).noOcclusion().lightLevel(state -> state.getValue(GlassWardBlock.CHARGES) * 4));
    /** The game itself remembers where they are. A broken ward is not one of them. */
    public static final DeferredHolder<PoiType, PoiType> WARD_POI = POIS.register("glass_ward", () -> new PoiType(wardsThatHold(), 0, 1));
    static {
        ITEMS.registerSimpleBlockItem(EYE_ALTAR);
        ITEMS.registerSimpleBlockItem(GLASS_WARD);
    }
    private static final int[] DIARY_PAGES = {4, 4, 4, 4, 6};
    public static final List<DeferredItem<Item>> DIARIES = IntStream.rangeClosed(1, DIARY_PAGES.length)
            .mapToObj(volume -> ITEMS.<Item>register("diary_" + volume, () -> new DiaryItem(volume, DIARY_PAGES[volume - 1]))).toList();

    static {
        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.behindtheglass"))
                .icon(() -> new ItemStack(TENANT_EGG.get()))
                .displayItems((params, out) -> {
                    out.accept(WINDOWPANE.get());
                    out.accept(ROPECUTTER.get());
                    out.accept(RED_CLAW.get());
                    DIARIES.forEach(diary -> out.accept(diary.get()));
                    out.accept(NIGHT_GLASS.get());
                    out.accept(TORN_PAGE.get());
                    out.accept(MAULER_CLAW.get());
                    out.accept(GLASS_EYE.get());
                    out.accept(EYE_ALTAR.get());
                    out.accept(GLASS_WARD.get());
                    out.accept(TENANT_EGG.get());
                    out.accept(BENT_EGG.get());
                    out.accept(KNOCKER_EGG.get());
                    out.accept(RIPPER_EGG.get());
                    out.accept(MAULER_EGG.get());
                    out.accept(SNATCHER_EGG.get());
                    out.accept(LISTENER_EGG.get());
                    out.accept(GALLOWS_EGG.get());
                })
                .build());
    }

    private static Set<BlockState> wardsThatHold() {
        return GLASS_WARD.get().getStateDefinition().getPossibleStates().stream().filter(state -> state.getValue(GlassWardBlock.CHARGES) > 0).collect(Collectors.toUnmodifiableSet());
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(BehindTheGlass.id(name)));
    }

    static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        SOUNDS.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        POIS.register(modBus);
        TABS.register(modBus);
        modBus.addListener(ModRegistry::attributes);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(TENANT.get(), TenantEntity.createAttributes().build());
        event.put(MIMIC.get(), TenantEntity.createAttributes().build());
        event.put(BENT.get(), BentEntity.createAttributes().build());
        event.put(KNOCKER.get(), KnockerEntity.createAttributes().build());
        event.put(RIPPER.get(), RipperEntity.createAttributes().build());
        event.put(MAULER.get(), MaulerEntity.createAttributes().build());
        event.put(SNATCHER.get(), SnatcherEntity.createAttributes().build());
        event.put(LISTENER.get(), ListenerEntity.createAttributes().build());
        event.put(GALLOWS.get(), GallowsEntity.createAttributes().build());
    }

    private ModRegistry() {}
}

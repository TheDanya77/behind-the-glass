package dev.danya.behindtheglass.item;

import dev.danya.behindtheglass.ModRegistry;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Keeps the Gallows away from a house. Every giant that comes up to it breaks one of its panes. */
public class GlassWardBlock extends Block {
    public static final int MAX_CHARGES = 3;
    public static final IntegerProperty CHARGES = IntegerProperty.create("charges", 0, MAX_CHARGES);
    /** Nothing in here is crushed or grabbed, at any height. */
    public static final double PROTECTS = 24;
    /** The body stays this far away: its feet are 14 blocks in front of it, and it can reach 17. */
    public static final double KEEPS_AWAY = 40;

    private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 16, 14);
    private static final int BORDER_POINTS = 90;

    public GlassWardBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(CHARGES, MAX_CHARGES));
    }

    /** All wards around this place that still hold, no matter how high or deep. */
    public static List<BlockPos> near(ServerLevel level, BlockPos pos, double distance) {
        return level.getPoiManager().getInSquare(type -> type.is(ModRegistry.WARD_POI.getKey()), pos, (int) Math.ceil(distance), PoiManager.Occupancy.ANY)
                .map(PoiRecord::getPos).filter(ward -> flatDistance(ward, Vec3.atCenterOf(pos)) < distance).toList();
    }

    public static double flatDistance(BlockPos ward, Vec3 pos) {
        return pos.subtract(Vec3.atCenterOf(ward)).horizontalDistance();
    }

    /** Something very big leans against it. */
    public static void crack(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof GlassWardBlock) || state.getValue(CHARGES) == 0) return;
        level.setBlockAndUpdate(pos, state.setValue(CHARGES, state.getValue(CHARGES) - 1));
        level.playSound(null, pos, ModRegistry.GLASS_SQUEAK.get(), SoundSource.BLOCKS, 3, 0.7F);
        level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 2, 0.7F);
        level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 30, 0.3, 0.3, 0.3, 0.12);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CHARGES);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    /** A new pane for a broken one. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (state.getValue(CHARGES) >= MAX_CHARGES || !stack.is(ModRegistry.NIGHT_GLASS.get())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide()) return ItemInteractionResult.SUCCESS;
        stack.consume(1, player);
        BlockState repaired = state.setValue(CHARGES, state.getValue(CHARGES) + 1);
        level.setBlockAndUpdate(pos, repaired);
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_PLACE, SoundSource.BLOCKS, 1.5F, 0.8F);
        tell(player, repaired);
        return ItemInteractionResult.SUCCESS;
    }

    /** Shows how strong it is, and where the border is. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer watcher) {
            tell(player, state);
            if (state.getValue(CHARGES) > 0) showBorder(watcher, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    private static void tell(Player player, BlockState state) {
        player.displayClientMessage(Component.translatable("message.behindtheglass.ward", state.getValue(CHARGES), MAX_CHARGES), true);
    }

    private static void showBorder(ServerPlayer player, BlockPos ward) {
        ServerLevel level = player.serverLevel();
        for (int i = 0; i < BORDER_POINTS; i++) {
            Vec3 point = Vec3.atCenterOf(ward).add(Vec3.directionFromRotation(0, 360F * i / BORDER_POINTS).scale(PROTECTS));
            BlockPos column = BlockPos.containing(point);
            if (!level.isLoaded(column)) continue;
            int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
            level.sendParticles(player, ParticleTypes.END_ROD, true, point.x, ground + 1.2, point.z, 4, 0.05, 0.7, 0.05, 0);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(4) >= state.getValue(CHARGES)) return;
        level.addParticle(ParticleTypes.END_ROD, pos.getX() + 0.2 + random.nextDouble() * 0.6, pos.getY() + 0.3 + random.nextDouble() * 0.6, pos.getZ() + 0.2 + random.nextDouble() * 0.6, 0, 0.01, 0);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("block.behindtheglass.glass_ward.tooltip", (int) PROTECTS).withStyle(ChatFormatting.GRAY));
    }
}

package dev.danya.behindtheglass.item;

import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.haunt.HauntDirector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** With a Glass Eye in it, it calls the Gallows. Only at night, and nobody knows when: the waiting is the worst part. */
public class EyeAltarBlock extends Block {
    public static final BooleanProperty EYE = BooleanProperty.create("eye");

    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 14, 15);
    private static final int FIRST_LOOK = 80;
    private static final int LOOK_TICKS = 20;
    /** Every 1.5 seconds on average, so it takes half a minute, or no time at all, or minutes. */
    private static final float CALL_CHANCE = 0.05F;
    private static final float OMEN_CHANCE = 0.14F;

    public EyeAltarBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(EYE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(EYE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (state.getValue(EYE) || !stack.is(ModRegistry.GLASS_EYE.get())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide()) return ItemInteractionResult.SUCCESS;
        // Without a night or a sky it could never come.
        if (level.getDifficulty() == Difficulty.PEACEFUL || level.dimensionType().hasCeiling() || level.dimensionType().hasFixedTime()) {
            player.displayClientMessage(Component.translatable("message.behindtheglass.altar.asleep"), true);
            return ItemInteractionResult.CONSUME;
        }
        stack.consume(1, player);
        level.setBlockAndUpdate(pos, state.setValue(EYE, true));
        level.scheduleTick(pos, this, FIRST_LOOK + level.random.nextInt(FIRST_LOOK));
        level.playSound(null, pos, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1, 0.6F);
        player.displayClientMessage(Component.translatable("message.behindtheglass.altar." + (level.isNight() ? "open" : "day")), true);
        return ItemInteractionResult.SUCCESS;
    }

    /** Changed your mind? As long as nothing has come, the eye can be taken back. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!state.getValue(EYE)) return InteractionResult.PASS;
        if (!level.isClientSide()) {
            level.setBlockAndUpdate(pos, state.setValue(EYE, false));
            if (!player.getInventory().add(new ItemStack(ModRegistry.GLASS_EYE.get()))) popResource(level, pos.above(), new ItemStack(ModRegistry.GLASS_EYE.get()));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(EYE)) return;
        level.scheduleTick(pos, this, LOOK_TICKS + random.nextInt(LOOK_TICKS));
        if (!level.isNight() || level.getDifficulty() == Difficulty.PEACEFUL) return;
        float roll = random.nextFloat();
        if (roll < CALL_CHANCE) {
            if (!HauntDirector.callGallows(level, pos)) return;
            Vec3 eye = Vec3.atCenterOf(pos).add(0, 0.6, 0);
            level.setBlockAndUpdate(pos, state.setValue(EYE, false));
            level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(ModRegistry.GLASS_EYE.get())), eye.x, eye.y, eye.z, 30, 0.15, 0.15, 0.15, 0.12);
            level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1.4F, 0.6F);
        } else if (roll < CALL_CHANCE + OMEN_CHANCE) {
            // Is this it? Usually not.
            HauntDirector.altarOmen(level, pos);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (state.getValue(EYE) && !next.is(this)) popResource(level, pos, new ItemStack(ModRegistry.GLASS_EYE.get()));
        super.onRemove(state, level, pos, next, moved);
    }
}

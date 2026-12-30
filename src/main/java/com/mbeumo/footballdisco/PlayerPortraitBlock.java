package com.mbeumo.footballdisco;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Decorative pixel-art portrait block of a football player.
 * The front face shows the portrait texture; the block can be rotated horizontally.
 *
 * <p>For the trigger block (Brian Mbeumo), pressing with an EMPTY hand starts
 * the irreversible event immediately (no confirmation screen).</p>
 */
public class PlayerPortraitBlock extends HorizontalDirectionalBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final MapCodec<PlayerPortraitBlock> CODEC = simpleCodec(PlayerPortraitBlock::new);

    private final boolean trigger;

    public PlayerPortraitBlock(BlockBehaviour.Properties properties) {
        this(properties, false);
    }

    public PlayerPortraitBlock(BlockBehaviour.Properties properties, boolean trigger) {
        super(properties);
        this.trigger = trigger;
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public boolean isTrigger() {
        return this.trigger;
    }

    @Override
    protected MapCodec<? extends PlayerPortraitBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    /**
     * Called when the player right-clicks with an EMPTY hand (vanilla 1.21.11 path:
     * useItemOn returns TRY_WITH_EMPTY_HAND, then useWithoutItem is invoked).
     */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, net.minecraft.core.BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (!this.trigger) {
            return InteractionResult.PASS;
        }
        ItemStack main = player.getItemInHand(InteractionHand.MAIN_HAND);
        ItemStack off = player.getItemInHand(InteractionHand.OFF_HAND);
        if (!main.isEmpty() || !off.isEmpty()) {
            // Only an empty hand triggers the event.
            return InteractionResult.PASS;
        }
        // No confirmation screen: the event starts immediately on the server.
        // Client side only consumes the click so nothing else happens locally.
        if (!level.isClientSide() && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            DiscoManager.requestStart(serverPlayer);
        }
        return InteractionResult.SUCCESS;
    }
}

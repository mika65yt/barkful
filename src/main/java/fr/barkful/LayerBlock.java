package fr.barkful;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A block that stacks in 8 layers, like snow layers, on the floor (half=bottom, grows up)
 * or on the ceiling (half=top, grows down). Every layer is solid and never melts.
 */
public class LayerBlock extends Block {
    public static final MapCodec<LayerBlock> CODEC = simpleCodec(LayerBlock::new);
    public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;
    public static final EnumProperty<Half> HALF = BlockStateProperties.HALF;

    private static final VoxelShape[] BOTTOM = new VoxelShape[9];
    private static final VoxelShape[] TOP = new VoxelShape[9];
    static {
        for (int i = 1; i <= 8; i++) {
            BOTTOM[i] = Block.box(0.0, 0.0, 0.0, 16.0, i * 2.0, 16.0);
            TOP[i] = Block.box(0.0, 16.0 - i * 2.0, 0.0, 16.0, 16.0, 16.0);
        }
        BOTTOM[0] = BOTTOM[1];
        TOP[0] = TOP[1];
    }

    /** The block this layer is made of, used for its name; null for the bark wood layers. */
    private final Block base;

    public LayerBlock(Properties properties) {
        this(properties, null);
    }

    public LayerBlock(Properties properties, Block base) {
        super(properties);
        this.base = base;
        this.registerDefaultState(this.stateDefinition.any().setValue(LAYERS, 1).setValue(HALF, Half.BOTTOM));
    }

    @Override
    public MapCodec<? extends LayerBlock> codec() {
        return CODEC;
    }

    @Override
    public MutableComponent getName() {
        return base == null ? super.getName() : Component.translatable("block.barkful.layer_of", base.getName());
    }

    private static VoxelShape shape(BlockState state) {
        int layers = state.getValue(LAYERS);
        return state.getValue(HALF) == Half.TOP ? TOP[layers] : BOTTOM[layers];
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape(state);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape(state);
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        if (state.getValue(LAYERS) < 8 && context.getItemInHand().is(this.asItem())) {
            if (!context.replacingClickedOnBlock()) {
                return true;
            }
            // Clicking the growing face adds a layer: the top for floor layers,
            // the underside for ceiling layers.
            Direction growing = state.getValue(HALF) == Half.TOP ? Direction.DOWN : Direction.UP;
            return context.getClickedFace() == growing;
        }
        return false;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState existing = context.getLevel().getBlockState(context.getClickedPos());
        if (existing.is(this)) {
            return existing.setValue(LAYERS, Math.min(8, existing.getValue(LAYERS) + 1));
        }
        // Like slabs: under a block (looking up) it hangs from the ceiling, on top of a
        // block it lies on the floor, on a side it follows the half that was clicked.
        Direction face = context.getClickedFace();
        Half half;
        if (face == Direction.DOWN) {
            half = Half.TOP;
        } else if (face == Direction.UP) {
            half = Half.BOTTOM;
        } else {
            double y = context.getClickLocation().y - context.getClickedPos().getY();
            half = y > 0.5 ? Half.TOP : Half.BOTTOM;
        }
        return this.defaultBlockState().setValue(HALF, half);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LAYERS, HALF);
    }
}

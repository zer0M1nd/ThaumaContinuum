package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Crimson and colored aspect banners, retaining the original free-standing placement rules. */
public final class CultistBannerBlock extends BaseEntityBlock {
    public static final IntegerProperty ROTATION=IntegerProperty.create("rotation",0,15);
    public static final BooleanProperty WALL=BooleanProperty.create("wall");
    public CultistBannerBlock() {
        super(Properties.of().strength(2.5f,10).sound(SoundType.WOOD).noCollission().noOcclusion());
        registerDefaultState(stateDefinition.any().setValue(ROTATION,0).setValue(WALL,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(ROTATION,WALL); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var side=context.getClickedFace();
        int rotation=side.getAxis().isVertical() ? Mth.floor((context.getRotation()+180)*16/360+.5)&15
                : switch(side) { case NORTH->8; case SOUTH->0; case WEST->4; case EAST->12; default->0; };
        return defaultBlockState().setValue(ROTATION,rotation).setValue(WALL,!side.getAxis().isVertical());
    }
    @Override public VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        if (!state.getValue(WALL)) return Shapes.box(.33,0,.33,.66,2,.66);
        return switch(state.getValue(ROTATION)) {
            case 0->Shapes.box(0,0,0,1,2,.25); case 8->Shapes.box(0,0,.75,1,2,1);
            case 12->Shapes.box(0,0,0,.25,2,1); case 4->Shapes.box(.75,0,0,1,2,1);
            default->Shapes.box(.33,0,.33,.66,2,.66);
        };
    }
    @Override public VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) { return Shapes.empty(); }
    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new CultistBannerBlockEntity(pos,state); }
    @Override public InteractionResult use(BlockState state,Level level,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit) {
        var held=player.getItemInHand(hand);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof CultistBannerBlockEntity banner && banner.color()>=0
                && (player.isShiftKeyDown() || held.getItem() instanceof EssentiaPhialItem)) {
            if (player.isShiftKeyDown()) banner.setAspect(null);
            else {
                var contents=((EssentiaPhialItem)held.getItem()).storedAspects(held);
                if (!contents.isEmpty()) { banner.setAspect(contents.aspects().get(0)); held.shrink(1); }
            }
            level.playSound(null,pos,net.minecraft.sounds.SoundEvents.WOOL_STEP,net.minecraft.sounds.SoundSource.BLOCKS,1,1);
        }
        return InteractionResult.SUCCESS;
    }
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,net.minecraft.world.entity.LivingEntity placer,net.minecraft.world.item.ItemStack stack) {
        super.setPlacedBy(level,pos,state,placer,stack);
        if (level.getBlockEntity(pos) instanceof CultistBannerBlockEntity banner) banner.applyItem(stack);
    }

    @Override public void playerWillDestroy(Level level,BlockPos pos,BlockState state,Player player) {
        // The original pre-harvest drop also ran in creative. Survival uses the ordinary loot table once.
        if (!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof CultistBannerBlockEntity banner) popResource(level,pos,banner.item());
        super.playerWillDestroy(level,pos,state,player);
    }
}

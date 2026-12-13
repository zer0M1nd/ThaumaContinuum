package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public  class AlembicBlock extends BaseEntityBlock {
    public AlembicBlock() { super(Properties.of().strength(3,10.2f).requiresCorrectToolForDrops().sound(net.minecraft.world.level.block.SoundType.METAL).noOcclusion()); }
    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new AlembicBlockEntity(pos,state); }
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,net.minecraft.world.entity.LivingEntity placer,ItemStack stack) {
        if (placer!=null && level.getBlockEntity(pos) instanceof AlembicBlockEntity alembic) alembic.face(placer.getDirection().getOpposite());
    }
    @Override public InteractionResult use(BlockState state,Level level,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof AlembicBlockEntity alembic)) return InteractionResult.PASS;
        var held=player.getItemInHand(hand);
        if (!level.mayInteract(player,pos) || !player.mayUseItemAt(pos,hit.getDirection(),held)) return InteractionResult.FAIL;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player.isShiftKeyDown() && alembic.filter()!=null) {
            alembic.removeLabel(); var side=hit.getDirection();
            level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level,pos.getX()+.5+side.getStepX()/3d,pos.getY()+.5,pos.getZ()+.5+side.getStepZ()/3d,new ItemStack(TCItems.JAR_LABEL.get())));
            sound(level,pos,TCSounds.PAGE.get(),1,1.1f); return InteractionResult.CONSUME;
        }
        if (held.isEmpty()) {
            if (player.isShiftKeyDown()) { alembic.empty(); sound(level,pos,net.minecraft.sounds.SoundEvents.GENERIC_SWIM,.5f,1+(level.random.nextFloat()-level.random.nextFloat())*.3f); }
            else {
                int message=alembic.aspect()==null || alembic.amount()==0 ? 1 : alembic.amount()<32*.4 ? 2 : alembic.amount()<32*.8 ? 3 : alembic.amount()<32 ? 4 : 5;
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("tile.alembic.msg."+message).withStyle(net.minecraft.ChatFormatting.DARK_AQUA),false);
            }
            sound(level,pos,TCSounds.ALEMBIC_KNOCK.get(),.2f,1);
        } else if (held.is(TCItems.JAR_LABEL.get()) && alembic.filter()==null) {
            var named=TCItems.JAR_LABEL.get().storedAspects(held); var selected=alembic.amount()>0 ? alembic.aspect() : named.isEmpty() ? null : named.aspects().get(0);
            if (selected!=null) { alembic.label(selected); held.shrink(1); sound(level,pos,TCSounds.PAGE.get(),1,.9f); }
        } else if (held.getItem() instanceof EssentiaJarItem && alembic.amount()>0) {
            if (fillJar(held,alembic,player,hand)) sound(level,pos,net.minecraft.sounds.SoundEvents.GENERIC_SWIM,.5f,1+(level.random.nextFloat()-level.random.nextFloat())*.3f);
        }
        return InteractionResult.CONSUME;
    }
    private static boolean fillJar(ItemStack held,AlembicBlockEntity alembic,Player player,InteractionHand hand) {
        var type=(EssentiaJarItem)held.getItem();
        var stored=type.storedAspects(held); var selected=alembic.aspect();
        if (!stored.isEmpty() && stored.amount(selected)==0 || held.hasTag() && held.getTag().contains("AspectFilter")
                && !selected.tag().equals(held.getTag().getString("AspectFilter"))) return false;
        int free=Math.max(0,type.capacity()-stored.amount(selected));
        int taken=type.voidJar() ? alembic.amount() : Math.min(free,alembic.amount());
        if (taken<=0 || !alembic.takeFromContainer(selected,taken)) return false;
        stored.add(selected,Math.min(taken,free));
        var result=type.withContents(held,stored);
        if(held.getCount()==1) player.setItemInHand(hand,result);
        else { held.shrink(1); if (!player.getInventory().add(result)) player.drop(result,false); }
        player.containerMenu.broadcastChanges(); return true;
    }
    private static void sound(Level level,BlockPos pos,net.minecraft.sounds.SoundEvent sound,float volume,float pitch) { level.playSound(null,pos,sound,net.minecraft.sounds.SoundSource.BLOCKS,volume,pitch); }
}

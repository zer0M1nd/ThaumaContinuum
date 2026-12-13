package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import me.zer0m1nd.thaumacont.base.aspect.Aspect;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;

/** Orientation is block state; cloth data is shared by placed and portable banners. */
public final class CultistBannerBlockEntity extends BlockEntity {
    private int color=-1;
    private Aspect aspect;
    public CultistBannerBlockEntity(BlockPos pos,BlockState state) { super(TCEldritch.CULTIST_BANNER_ENTITY.get(),pos,state); }
    public int color() { return color; }
    public Aspect aspect() { return aspect; }
    public static int color(CompoundTag tag) {
        int value=tag!=null && tag.contains("color",99)?tag.getInt("color"):-1;
        return value>=0 && value<16?value:-1;
    }
    public static Aspect aspect(CompoundTag tag) {
        return tag==null?null:TCAspects.catalog().find(tag.getString("aspect")).orElse(null);
    }
    public void applyItem(ItemStack stack) {
        color=color(stack.getTag()); aspect=aspect(stack.getTag()); sync();
    }
    public void setAspect(Aspect value) { aspect=value; sync(); }
    private void sync() {
        setChanged();
        if (level!=null && !level.isClientSide) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);
    }
    public ItemStack item() {
        var stack=new ItemStack(TCEldritch.CULTIST_BANNER_ITEM.get());
        if (color>=0 || aspect!=null) {
            stack.getOrCreateTag().putByte("color",(byte)color);
            if (aspect!=null) stack.getOrCreateTag().putString("aspect",aspect.tag());
        }
        return stack;
    }
    public static ItemStack colored(int color) {
        if (color<0 || color>15) throw new IllegalArgumentException("Banner color outside 0..15");
        var stack=new ItemStack(TCEldritch.CULTIST_BANNER_ITEM.get());
        stack.getOrCreateTag().putByte("color",(byte)color); return stack;
    }
    @Override protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag); tag.putByte("color",(byte)color);
        tag.putString("aspect",aspect==null?"":aspect.tag());
    }
    @Override public void load(CompoundTag tag) { super.load(tag); color=color(tag); aspect=aspect(tag); }
    @Override public CompoundTag getUpdateTag() { return saveWithoutMetadata(); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public AABB getRenderBoundingBox() { return new AABB(worldPosition).expandTowards(0,1,0); }
}

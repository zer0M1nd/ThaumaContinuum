package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import me.zer0m1nd.thaumacont.base.aspect.*;

/** Searches a shuffled 33-cube sixteen cells per tick, removing at most one flux quantum. */
public class FluxScrubberBlockEntity extends BlockEntity implements EssentiaTransport {
    private static final int CUBE_SIDE = 33, CUBE_VOLUME = CUBE_SIDE * CUBE_SIDE * CUBE_SIDE, COPRIME_STEP = 22193;
    private int essentia,charges,power,phase;
    private int remainingChecks,permCursor,visBackoff;
    public FluxScrubberBlockEntity(BlockPos pos,BlockState state) { super(TCArcane.FLUX_SCRUBBER_ENTITY.get(),pos,state); }
    public Direction facing() { return getBlockState().getValue(FluxScrubberBlock.FACING); }
    public int power() { return power; } public int charges() { return charges; } public int phase() { return phase; }
    public int uncheckedCount() { return remainingChecks; }
    public void tick() {
        if (level==null) return;
        if (phase==0) phase=level.random.nextInt(1000);
        if (level.isClientSide) return;
        if (charges>=4) { charges-=4; if (level.random.nextInt(4)==0) essentia=Math.min(4,essentia+1); setChanged(); }
        if (power<5) {
            if (visBackoff>0) visBackoff--;
            else {
                int drawn=VisNetwork.drain(level,worldPosition,TCAspects.catalog().require("aer"),10);
                if (drawn>0) { power+=drawn;setChanged(); }
                else visBackoff=10;
            }
        } else visBackoff=0;
        if (power>=5) checkFlux();
    }
    private void checkFlux() {
        if (remainingChecks<=0) {
            remainingChecks=CUBE_VOLUME;
            permCursor=level.random.nextInt(CUBE_VOLUME);
        }
        var target=new BlockPos.MutableBlockPos();
        for (int i=0;i<16&&remainingChecks>0;i++) {
            int idx=permCursor;
            permCursor+=COPRIME_STEP;
            if (permCursor>=CUBE_VOLUME) permCursor-=CUBE_VOLUME;
            remainingChecks--;
            int dx=(idx/(CUBE_SIDE*CUBE_SIDE))-16;
            int rem=idx%(CUBE_SIDE*CUBE_SIDE);
            int dy=(rem/CUBE_SIDE)-16;
            int dz=(rem%CUBE_SIDE)-16;
            if (dx*dx+dy*dy+dz*dz>=256) continue;
            target.setWithOffset(worldPosition,dx,dy,dz);
            if (level.isOutsideBuildHeight(target) || !level.hasChunkAt(target)) continue;
            var state=level.getBlockState(target);
            if (!state.is(TCArcane.FLUX_GOO.get())&&!state.is(TCArcane.FLUX_GAS.get())) continue;
            int quanta=state.getValue(FiniteFluidBlock.QUANTA);
            var next=quanta>1 ? state.setValue(FiniteFluidBlock.QUANTA,quanta-1) : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
            var immutable=target.immutable();
            if (!level.setBlock(immutable,next,3)) continue;
            power-=5;charges++;setChanged();
            var at=net.minecraft.world.phys.Vec3.atLowerCornerOf(immutable);
            me.zer0m1nd.thaumacont.base.network.TCNetwork.CHANNEL.send(net.minecraftforge.network.PacketDistributor.NEAR.with(()->new net.minecraftforge.network.PacketDistributor.TargetPoint(at.x,at.y,at.z,32,level.dimension())),new me.zer0m1nd.thaumacont.base.network.FocusEffectPacket(level.dimension().location(),me.zer0m1nd.thaumacont.base.network.FocusEffectPacket.Kind.BLOCK_SPARKLE,at,at,1,0xDD00FF));
            return;
        }
    }
    @Override public boolean connectable(Direction face) { return face==facing(); }
    @Override public boolean canInput(Direction face) { return false; }
    @Override public boolean canOutput(Direction face) { return face==facing(); }
    @Override public Aspect suctionType(Direction face) { return null; }
    @Override public int suction(Direction face) { return 0; }
    @Override public int minimumSuction() { return 0; }
    @Override public Aspect essentiaType(Direction face) { return TCAspects.catalog().require("praecantatio"); }
    @Override public int essentiaAmount(Direction face) { return essentia; }
    @Override public int takeEssentia(Aspect aspect,int amount,Direction face) { if(!canOutput(face) || !essentiaType(face).equals(aspect))return 0; int taken=Math.max(0,Math.min(essentia,amount)); if (taken>0) { essentia-=taken;setChanged(); } return taken; }
    @Override public int addEssentia(Aspect aspect,int amount,Direction face) { return 0; }
    @Override protected void saveAdditional(CompoundTag tag) { super.saveAdditional(tag);tag.putInt("charges",charges);tag.putInt("power",power);tag.putInt("essentia",essentia); }
    @Override public void load(CompoundTag tag) { super.load(tag);charges=Math.max(0,tag.getInt("charges"));power=Math.max(0,tag.getInt("power"));essentia=Math.max(0,tag.getInt("essentia"));remainingChecks=0;permCursor=0;visBackoff=0;phase=0; }
}

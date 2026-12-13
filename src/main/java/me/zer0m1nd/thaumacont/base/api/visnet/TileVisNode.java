package me.zer0m1nd.thaumacont.base.api.visnet;

public abstract class TileVisNode extends me.zer0m1nd.thaumacont.base.content.VisNetworkNodeBlockEntity {
    protected TileVisNode(net.minecraft.world.level.block.entity.BlockEntityType<?> type,net.minecraft.core.BlockPos pos,net.minecraft.world.level.block.state.BlockState state) { super(type,pos,state); }
}

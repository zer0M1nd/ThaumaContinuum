package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import me.zer0m1nd.thaumacont.base.network.FocusEffectPacket;
import me.zer0m1nd.thaumacont.base.research.KnowledgeSavedData;
import me.zer0m1nd.thaumacont.base.research.PlayerKnowledge;

public  class EldritchTrapBlockEntity extends BlockEntity {
    private int delay=20;
    public EldritchTrapBlockEntity(BlockPos pos,BlockState state) { super(TCEldritch.TRAP_ENTITY.get(),pos,state); }
    public void tick() {
        if (!(level instanceof ServerLevel server) || delay-->0) return;
        delay=10+server.random.nextInt(25); Vec3 center=Vec3.atCenterOf(worldPosition);
        var player=server.getNearestPlayer(center.x,center.y,center.z,3,false);
        if (player==null) return;
        player.hurt(server.damageSources().magic(),2);
        if (server.random.nextBoolean()) {
            int amount=1+server.random.nextInt(2);
            if (player instanceof ServerPlayer recipient && !me.zer0m1nd.thaumacont.base.config.TCConfig.SERVER.disableWarp.get()) {
                KnowledgeSavedData.get(server.getServer()).addWarp(recipient, server.random::nextInt, PlayerKnowledge.WarpKind.TEMPORARY, amount);
            }
        }
        FocusEffectPacket.lightning(server,center,player.getEyePosition());
    }
}

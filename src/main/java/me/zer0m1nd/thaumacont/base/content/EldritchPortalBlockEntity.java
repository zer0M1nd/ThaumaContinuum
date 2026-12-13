package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import me.zer0m1nd.thaumacont.base.network.ResearchCompletionPacket;
import me.zer0m1nd.thaumacont.base.research.WarpFeedback;
import me.zer0m1nd.thaumacont.base.network.TCNetwork;
import me.zer0m1nd.thaumacont.base.research.KnowledgeSavedData;
import me.zer0m1nd.thaumacont.base.research.ResearchCatalogs;

public  class EldritchPortalBlockEntity extends BlockEntity {
    private int ticks,opening=-1;
    public EldritchPortalBlockEntity(BlockPos pos,BlockState state) { super(TCEldritch.PORTAL_ENTITY.get(),pos,state); }
    public int opening() { return opening; }
    public void tick() {
        ticks++;
        if (level==null) return;
        if (level.isClientSide) {
            if (opening<30) opening++;
            if (ticks%250==0) level.playLocalSound(worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5,
                    TCSounds.EVIL_PORTAL.get(),SoundSource.BLOCKS,1,1,false);
            return;
        }
        if (!(level instanceof ServerLevel server) || ticks%5!=0) return;
        for (ServerPlayer player:server.getEntitiesOfClass(ServerPlayer.class,new AABB(worldPosition).inflate(.5,1,.5))) {
            if (player.isPassenger() || player.isVehicle()) continue;
            boolean cooling=player.isOnPortalCooldown(); player.setPortalCooldown(100);
            if (cooling) continue;
            boolean entering=!server.dimension().equals(TCEldritch.OUTER_LANDS);
            ServerLevel destination=server.getServer().getLevel(entering ? TCEldritch.OUTER_LANDS : Level.OVERWORLD);
            if (destination==null || !EldritchPortalTravel.transfer(player,destination)) continue;
            if (entering) {
                var feedback = new WarpFeedback();
                KnowledgeSavedData.get(server.getServer()).update(player,server.random::nextInt,
                        knowledge->ResearchCatalogs.progression().completeTrusted(knowledge,"ENTEROUTER",me.zer0m1nd.thaumacont.base.config.TCConfig.SERVER.disableWarp.get()), feedback)
                        .ifPresent(result->TCNetwork.send(player,ResearchCompletionPacket.from(feedback.completion(result))));
            }
        }
    }
    @Override public AABB getRenderBoundingBox() { return new AABB(worldPosition).inflate(1); }
}

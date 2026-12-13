package me.zer0m1nd.thaumacont.base.api.wands.placement;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid="thaumacontinuum")
public class PlacementQueue {
    @FunctionalInterface public interface BlockAction { boolean execute(ServerPlayer player,ServerLevel level,BlockPos pos); }
    private record Key(UUID owner,ResourceLocation kind) {}
    private record Job(ArrayDeque<BlockPos> remaining,int rate,BlockAction action) {}
    private static final Map<ServerLevel,LinkedHashMap<Key,Job>> LEVELS=new WeakHashMap<>();
    public static void clear(ServerPlayer p,ResourceLocation kind) {
        var jobs=LEVELS.get(p.serverLevel());if(jobs!=null)jobs.remove(new Key(p.getUUID(),kind));
    }
    public static void enqueue(ServerPlayer p,ResourceLocation kind,List<BlockPos> positions,int blocksPerTick,int maxQueued,BlockAction action) {
        clear(p,kind);
        var queue=new ArrayDeque<BlockPos>();
        positions.stream().distinct().limit(Math.max(0,Math.min(16384,maxQueued))).map(BlockPos::immutable).forEach(queue::add);
        if(!queue.isEmpty()) LEVELS.computeIfAbsent(p.serverLevel(),k->new LinkedHashMap<>()).put(new Key(p.getUUID(),kind),
                new Job(queue,Math.max(1,Math.min(64,blocksPerTick)),action));
    }
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        if(event.phase!=TickEvent.Phase.END || !(event.level instanceof ServerLevel level))return;
        var jobs=LEVELS.get(level);if(jobs==null)return;
        int budget=64;var used=new HashMap<UUID,Integer>();
        for(var key:List.copyOf(jobs.keySet())){
            var job=jobs.get(key);if(job==null)continue;
            var player=level.getServer().getPlayerList().getPlayer(key.owner);
            if(player==null || !player.isAlive() || player.isSpectator() || player.level()!=level){jobs.remove(key);continue;}
            int quota=Math.min(budget,job.rate-used.getOrDefault(key.owner,0));
            for(int i=0;i<quota && jobs.get(key)==job && !job.remaining.isEmpty();i++){
                var pos=job.remaining.remove();budget--;used.merge(key.owner,1,Integer::sum);
                if(level.hasChunkAt(pos)&&level.getWorldBorder().isWithinBounds(pos)&&!level.isOutsideBuildHeight(pos))
                    job.action.execute(player,level,pos);
            }
            if(jobs.remove(key,job) && !job.remaining.isEmpty())jobs.put(key,job);
            if(budget==0)break;
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        for(var jobs:LEVELS.values())jobs.keySet().removeIf(key->key.owner.equals(event.getEntity().getUUID()));
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload event){if(event.getLevel() instanceof ServerLevel level)LEVELS.remove(level);}
}

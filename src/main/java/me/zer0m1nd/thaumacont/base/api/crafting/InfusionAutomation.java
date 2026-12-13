package me.zer0m1nd.thaumacont.base.api.crafting;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayerFactory;

/** Use the placer’s existing research and the world's interaction checks, also when offline. */
public final class InfusionAutomation {
    private InfusionAutomation(){}
    public static ServerPlayer actor(ServerLevel level,UUID owner,String name,BlockPos device){
        var online=level.getServer().getPlayerList().getPlayer(owner);
        if(online!=null&&online.serverLevel()==level)return online;
        var actor=FakePlayerFactory.get(level,new GameProfile(owner,name));
        actor.setPos(device.getX()+.5,device.getY()+.5,device.getZ()+.5);return actor;
    }
    public static boolean permitted(ServerPlayer actor,BlockPos pos){
        return !actor.isSpectator()&&actor.mayBuild()&&actor.level().hasChunkAt(pos)&&actor.level().mayInteract(actor,pos)&&actor.mayUseItemAt(pos,Direction.UP,ItemStack.EMPTY);
    }
}

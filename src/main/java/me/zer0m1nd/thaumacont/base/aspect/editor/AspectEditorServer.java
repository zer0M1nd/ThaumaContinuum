package me.zer0m1nd.thaumacont.base.aspect.editor;

import com.google.gson.*;
import java.nio.file.Path;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import me.zer0m1nd.thaumacont.base.network.*;

@Mod.EventBusSubscriber(modid="thaumacontinuum")
public class AspectEditorServer {
    private static final Map<UUID,Session> sessions=new HashMap<>();
    private static boolean reloading;
    public static class Session {
        public UUID token=UUID.randomUUID();
        public long last=System.currentTimeMillis();
        public EditorUpload.Receiver receiver=new EditorUpload.Receiver();
        public int bytes;
        public boolean saving;
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent event){
        var editor=Commands.literal("aspecteditor").requires(s->s.hasPermission(2)).executes(c->{open(c.getSource().getPlayerOrException());return 1;});
        EditorPackCommands.register(event.getDispatcher(),editor);
    }
    public static boolean authorized(ServerPlayer player){return player!=null&&player.hasPermissions(2);}
    public static void open(ServerPlayer player){
        if(!authorized(player))return;
        try{
            var session=new Session();sessions.put(player.getUUID(),session);
            String name=EditorPackStore.nextName(player.server.getWorldPath(LevelResource.DATAPACK_DIR),player.getGameProfile().getName());
            TCNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(()->player),new AspectEditorOpen(session.token,name));
        }catch(Exception e){player.sendSystemMessage(net.minecraft.network.chat.Component.literal("无法打开要素编辑器："+e.getMessage()));}
    }
    public static void save(ServerPlayer player,AspectEditorSave frame){
        if(!authorized(player))return;
        var session=sessions.get(player.getUUID());
        if(session==null||!session.token.equals(frame.token())||session.saving)return;
        try{
            long now=System.currentTimeMillis();
            if(frame.index()>0&&now-session.last>30000)throw new IllegalArgumentException("上传超时，请重新保存");
            if(reloading)throw new IllegalArgumentException("另一位管理员正在保存，请稍后重试");
            if(frame.count()<1||frame.count()>192||frame.bytes().length>24576)throw new IllegalArgumentException("编辑内容过大");
            if(frame.index()==0){session.receiver=new EditorUpload.Receiver();session.bytes=0;}
            session.last=now;session.bytes+=frame.bytes().length;
            if(session.bytes>4*1024*1024)throw new IllegalArgumentException("编辑内容超过 4 MiB");
            var complete=session.receiver.accept(frame.index(),frame.count(),frame.bytes());
            if(complete.isEmpty())return;
            var json=JsonParser.parseString(complete.get()).getAsJsonObject();
            var rows=json.getAsJsonObject("data").getAsJsonArray("entries");
            if(rows.isEmpty()||rows.size()>EditorDefinitions.MAX_ENTRIES)throw new IllegalArgumentException("无效的修改数量");
            for(var value:rows){
                var row=value.getAsJsonObject();
                if(!row.keySet().stream().allMatch(Set.of("target","nbt","set")::contains))throw new IllegalArgumentException("编辑器上传只接受 target、nbt 和 set");
                EditorWorldPack.validateDraft(row);
            }
            String name=json.get("name").getAsString();if(name.length()>64)throw new IllegalArgumentException("修改说明过长");
            String author=player.getGameProfile().getName();session.saving=true;
            submit(player.server,path->EditorPackStore.write(path,name,author,rows),List.of(),(ok,message)->{
                session.saving=false;
                if(sessions.get(player.getUUID())==session)reply(player,session,ok,message,author);
            });
        }catch(Exception e){session.saving=false;session.receiver=new EditorUpload.Receiver();session.bytes=0;reply(player,session,false,"保存失败："+e.getMessage(),"");}
    }
    @FunctionalInterface interface Operation {EditorPackStore.Saved write(Path root)throws Exception;}
    static void submit(MinecraftServer server,Operation operation,Collection<String> disable,BiConsumer<Boolean,String> notify)throws Exception{
        if(reloading)throw new IllegalStateException("要素编辑器正在重载，请稍后重试");
        var root=server.getWorldPath(LevelResource.DATAPACK_DIR);
        var previous=List.copyOf(server.getPackRepository().getSelectedIds());
        var saved=operation.write(root);reloading=true;
        var selected=new LinkedHashSet<>(previous);selected.removeAll(disable);selected.remove(saved.packId());selected.add(saved.packId());
        try{
            server.getPackRepository().reload();
            server.reloadResources(selected).whenComplete((ignored,error)->server.execute(()->{
                if(error!=null){rollback(server,root,previous,error,notify);return;}
                reloading=false;
                try{EditorWorldPack.finish(root);}
                catch(Exception cleanup){me.zer0m1nd.thaumacont.base.ThaumaContinuum.LOGGER.warn("Retaining previous aspect editor transaction",cleanup);}
                notify.accept(true,"已生效 · "+saved.displayName()+" (#"+saved.order()+")");
            }));
        }catch(Exception failure){rollback(server,root,previous,failure,notify);}
    }
    private static void rollback(MinecraftServer server,Path root,Collection<String> previous,Throwable error,BiConsumer<Boolean,String> notify){
        me.zer0m1nd.thaumacont.base.ThaumaContinuum.LOGGER.error("Aspect editor reload failed",error);
        try{
            EditorWorldPack.rollback(root);
            server.getPackRepository().reload();
            server.reloadResources(previous).whenComplete((ignored,failure)->server.execute(()->{
                reloading=false;
                if(failure!=null)me.zer0m1nd.thaumacont.base.ThaumaContinuum.LOGGER.error("Could not reload previous editor state",failure);
                notify.accept(false,failure==null?"重载失败，已恢复上次保存。":"重载与恢复失败，请检查服务端日志。");
            }));
        }catch(Exception failure){reloading=false;me.zer0m1nd.thaumacont.base.ThaumaContinuum.LOGGER.error("Aspect editor restoration failed",failure);notify.accept(false,"恢复失败，请检查服务端日志。");}
    }
    private static void reply(ServerPlayer player,Session session,boolean ok,String message,String next){
        if(message.length()>1000)message=message.substring(0,1000);
        TCNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(()->player),new AspectEditorResult(session.token,ok,message,next));
    }
    @SubscribeEvent public static void logout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e){sessions.remove(e.getEntity().getUUID());}
    @SubscribeEvent public static void stop(net.minecraftforge.event.server.ServerStoppedEvent e){sessions.clear();reloading=false;}
}

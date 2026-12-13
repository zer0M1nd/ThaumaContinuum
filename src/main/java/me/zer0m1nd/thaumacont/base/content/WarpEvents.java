package me.zer0m1nd.thaumacont.base.content;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;
import me.zer0m1nd.thaumacont.base.api.research.WarpBehaviors;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;
import me.zer0m1nd.thaumacont.base.config.TCConfig;
import me.zer0m1nd.thaumacont.base.network.*;
import me.zer0m1nd.thaumacont.base.research.*;

/** Timed warp encounters and the normal route into eldritch research. */
@Mod.EventBusSubscriber(modid="thaumacontinuum")
public  class WarpEvents {
    /** Fortress armor supplies this when its mask equipment system is installed. */
    public interface MaskProtection { boolean protectsFromWarp(ItemStack stack); }
    private WarpEvents() {}
    @SubscribeEvent public static void finishEating(net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var hunger=player.getEffect(TCEffects.UNNATURAL_HUNGER.get()); if (hunger==null) return;
        var food=event.getItem();
        if (food.is(Items.ROTTEN_FLESH) || food.is(TCItems.ZOMBIE_BRAIN.get())) {
            int amplifier=hunger.getAmplifier()-1,duration=hunger.getDuration()-600;
            player.removeEffect(TCEffects.UNNATURAL_HUNGER.get());
            if (amplifier>=0 && duration>0) {
                var next=new MobEffectInstance(TCEffects.UNNATURAL_HUNGER.get(),duration,amplifier,true,true);
                next.setCurativeItems(new ArrayList<>(List.of(new ItemStack(Items.ROTTEN_FLESH),new ItemStack(TCItems.ZOMBIE_BRAIN.get())))); player.addEffect(next);
            }
            player.sendSystemMessage(Component.translatable("warp.text.hunger.2").withStyle(ChatFormatting.DARK_GREEN,ChatFormatting.ITALIC));
        } else if (food.getFoodProperties(player)!=null)
            player.sendSystemMessage(Component.translatable("warp.text.hunger.1").withStyle(ChatFormatting.DARK_RED,ChatFormatting.ITALIC));
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase!=TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount<=0 || player.tickCount%2000!=0 || TCConfig.SERVER.disableWarp.get()
                || player.hasEffect(TCEffects.WARP_WARD.get())) return;
        check(player);
    }
    public static void check(ServerPlayer player) {
        if (!effectsAllowed(player)) return;
        var random=player.serverLevel().random;
        var data=KnowledgeSavedData.get(player.server);
        ItemStack helmet=player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
        boolean mask=helmet.getItem() instanceof MaskProtection protection && protection.protectsFromWarp(helmet);
        var roll=data.update(player,random::nextInt,
                knowledge->WarpEventRules.roll(knowledge,WarpingGear.equipped(player),mask,random::nextInt));
        if (roll.triggered() && WarpEventCatalog.apply(player, roll.eventId(), roll.strength(), true)) {
            unlock(player,roll.lastingWarp());
        }
        data.update(player,random::nextInt,knowledge->{ knowledge.changeWarp(PlayerKnowledge.WarpKind.TEMPORARY,-1); return null; });
    }
    /** Shared execution gate, also for addons that retain queued warp encounters. */
    public static boolean effectsAllowed(ServerPlayer player) {
        return !WarpLoginProtection.isWaiting(player) && player.isAlive() && !player.isSpectator() && !player.getAbilities().instabuild
                && !TCConfig.SERVER.disableWarp.get() && !player.hasEffect(TCEffects.WARP_WARD.get())
                && KnowledgeSavedData.get(player.server).snapshot(player.getUUID())
                    .map(k -> k.totalWarp()>0).orElse(false);
    }
    /** Debug entry point: bypass chance and ward, but never trigger an event at zero warp. */
    public static void force(ServerPlayer player, WarpEventRules.Event event, int strength) {
        if(KnowledgeSavedData.get(player.server).snapshot(player.getUUID()).map(k->k.totalWarp()<=0).orElse(true))return;
        WarpEventCatalog.apply(player, "thaumacontinuum:" + event.name().toLowerCase(java.util.Locale.ROOT),
                Math.max(10,Math.min(100,strength)), false);
    }
    private static void message(ServerPlayer player,int number) {
        message(player, "warp.text." + number);
    }
    static void message(ServerPlayer player, String key) {
        player.sendSystemMessage(Component.translatable(key).withStyle(ChatFormatting.DARK_PURPLE,ChatFormatting.ITALIC));
    }
    static void visual(ServerPlayer player,FocusEffectPacket.Kind kind) {
        TCNetwork.send(player,new FocusEffectPacket(player.level().dimension().location(),kind,player.position(),player.position(),1,0));
    }
    private static void potion(ServerPlayer player,MobEffect effect,int ticks,int amplifier,boolean ambient,boolean incurable,boolean hunger) {
        var instance=new MobEffectInstance(effect,ticks,amplifier,ambient,true);
        if (incurable) instance.setCurativeItems(hunger ? new ArrayList<>(List.of(new ItemStack(Items.ROTTEN_FLESH),new ItemStack(TCItems.ZOMBIE_BRAIN.get()))) : new ArrayList<>());
        player.addEffect(instance);
    }
    static void registerBehaviors() {
        WarpBehaviors.register("thaumacontinuum:none", context -> {});
        WarpBehaviors.register("thaumacontinuum:message", context -> {});
        WarpBehaviors.register("thaumacontinuum:potion", context -> {
            var p = context.params();
            var effect = ForgeRegistries.MOB_EFFECTS.getValue(ResourceLocation.parse(p.get("effect").getAsString()));
            if (effect != null) potion(context.player(), effect, number(p.get("duration"), context.strength(), 1_000_000),
                    amplifier(p.get("amplifier"), context.strength()), flag(p, "ambient", true),
                    flag(p, "incurable", false), flag(p, "hunger", false));
        });
        WarpBehaviors.register("thaumacontinuum:insight", context ->
                insight(context.player(), Math.max(1, number(context.params().get("count"), context.strength(), 256))));
        java.util.function.Consumer<WarpBehaviors.Context> mist = context ->
                mist(context.player(), number(context.params().get("count"), context.strength(), 8));
        WarpBehaviors.register("thaumacontinuum:mist", mist);
        WarpBehaviors.register("thaumacontinuum:spawn_guardians", mist);
        WarpBehaviors.register("thaumacontinuum:spawn_spiders", context -> {
            var p = context.params();
            spiders(context.player(), number(p.get("count"), context.strength(), 50), flag(p, "real", false));
        });
        WarpBehaviors.register("thaumacontinuum:relief", context -> {
            var player = context.player();
            var store = KnowledgeSavedData.get(player.server);
            var feedback = new WarpFeedback();
            store.update(player, player.getRandom()::nextInt, knowledge -> {
                knowledge.changeWarp(PlayerKnowledge.WarpKind.STICKY, -1);
                return null;
            }, feedback);
            if (feedback.delta(PlayerKnowledge.WarpKind.STICKY) < 0)
                visual(player, FocusEffectPacket.Kind.WARP_RELIEF);
        });
    }
    static void validateParameters(String behavior, JsonObject params) {
        switch (behavior) {
            case "thaumacontinuum:potion" -> {
                var id = ResourceLocation.parse(params.get("effect").getAsString());
                if (net.minecraftforge.fml.ModList.get() != null && !ForgeRegistries.MOB_EFFECTS.containsKey(id))
                    throw new IllegalArgumentException("Unknown params.effect: " + id);
                number(params.get("duration"), 100, 1_000_000);
                amplifier(params.get("amplifier"), 100);
                flag(params, "ambient", true); flag(params, "incurable", false); flag(params, "hunger", false);
            }
            case "thaumacontinuum:insight" -> number(params.get("count"), 100, 256);
            case "thaumacontinuum:mist", "thaumacontinuum:spawn_guardians" -> number(params.get("count"), 100, 8);
            case "thaumacontinuum:spawn_spiders" -> { number(params.get("count"), 100, 50); flag(params, "real", false); }
        }
    }
    private static boolean flag(JsonObject params, String key, boolean fallback) {
        if (!params.has(key)) return fallback;
        var value = params.getAsJsonPrimitive(key);
        if (!value.isBoolean()) throw new IllegalArgumentException("params." + key + " must be a boolean");
        return value.getAsBoolean();
    }
    private static int amplifier(JsonElement value, int strength) {
        if (value == null) return 0;
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() && value.getAsString().equals("scaled"))
            return Math.min(3, strength / 15);
        return number(value, strength, 255);
    }
    private static int number(JsonElement value, int strength, int limit) {
        if (value == null) throw new IllegalArgumentException("Missing numeric behavior parameter");
        if (!value.isJsonObject()) {
            int fixed = value.getAsBigDecimal().intValueExact();
            if (fixed < 0 || fixed > limit) throw new IllegalArgumentException("Value must be in 0.." + limit);
            return fixed;
        }
        var formula = value.getAsJsonObject();
        int per = formula.get("per_strength").getAsBigDecimal().intValueExact();
        int divisor = formula.get("divisor").getAsBigDecimal().intValueExact();
        int max = formula.get("max").getAsBigDecimal().intValueExact();
        if (per < 0 || divisor < 1 || max < 0 || max > limit) throw new IllegalArgumentException("Invalid scaled parameter " + formula);
        return (int)Math.min(max, (long)strength * per / divisor);
    }
    private static void insight(ServerPlayer player,int times) {
        var random=player.serverLevel().random;
        var rewards=KnowledgeSavedData.get(player.server).update(player,random::nextInt,knowledge->{
            var result=new ArrayList<ScanFeedbackPacket.Reward>(); var primals=TCAspects.catalog().primals();
            for (int count=1+random.nextInt(times);count>0;count--) {
                var aspect=primals.get(random.nextInt(6)); knowledge.changePool(aspect,(short)1);
                result.add(new ScanFeedbackPacket.Reward(aspect.tag(),(short)1,false));
            }
            return result;
        });
        TCNetwork.send(player,new ScanFeedbackPacket(ScanRules.Status.SUCCESS,"",rewards));
    }
    private static void unlock(ServerPlayer player,int lasting) {
        var knowledge=KnowledgeSavedData.get(player.server).snapshot(player.getUUID()).orElseThrow();
        if (lasting>10 && !knowledge.researchMarkers().contains("BATHSALTS") && !knowledge.researchMarkers().contains("@BATHSALTS")) {
            complete(player,"@BATHSALTS"); message(player,8); TCNetwork.send(player,new CluePacket("BATHSALTS"));
        }
        if (lasting>25 && !knowledge.researchMarkers().contains("ELDRITCHMINOR")) { insight(player,10); complete(player,"ELDRITCHMINOR"); }
        if (lasting>50 && !knowledge.researchMarkers().contains("ELDRITCHMAJOR")) { insight(player,20); complete(player,"ELDRITCHMAJOR"); }
    }
    private static void complete(ServerPlayer player,String key) {
        var feedback = new WarpFeedback();
        var result=KnowledgeSavedData.get(player.server).update(player,player.serverLevel().random::nextInt,
                knowledge->ResearchCatalogs.progression().completeTrusted(knowledge,key,TCConfig.SERVER.disableWarp.get()), feedback);
        if (!key.startsWith("@")) result.ifPresent(completion->TCNetwork.send(player,ResearchCompletionPacket.from(feedback.completion(completion))));
    }
    private static boolean position(ServerPlayer player,Mob mob) {
        var level=player.serverLevel(); var random=level.random; var center=player.blockPosition();
        for (int attempt=0;attempt<50;attempt++) {
            var feet=center.offset((7+random.nextInt(18))*(random.nextInt(3)-1),
                    (7+random.nextInt(18))*(random.nextInt(3)-1),(7+random.nextInt(18))*(random.nextInt(3)-1));
            if (!level.getBlockState(feet.below()).isFaceSturdy(level,feet.below(),Direction.UP)) continue;
            mob.setPos(feet.getX(),feet.getY(),feet.getZ());
            if (level.isUnobstructed(mob) && level.noCollision(mob) && !level.containsAnyLiquid(mob.getBoundingBox())) return true;
        }
        return false;
    }
    private static void mist(ServerPlayer player,int count) {
        visual(player,FocusEffectPacket.Kind.MIST_LONG);
        for (int i=0;i<Math.min(8,count);i++) {
            var guardian=TCEntities.ELDRITCH_GUARDIAN.get().create(player.serverLevel());
            if (guardian!=null && position(player,guardian)) { guardian.setTarget(player); player.serverLevel().addFreshEntity(guardian); }
        }
    }
    private static void spiders(ServerPlayer player,int warp,boolean real) {
        for (int i=0;i<Math.min(50,warp);i++) {
            var spider=TCEntities.MIND_SPIDER.get().create(player.serverLevel());
            if (spider==null || !position(player,spider)) continue;
            spider.setTarget(player);
            if (!real) { spider.setViewer(player.getGameProfile().getName()); spider.setHarmless(true); }
            player.serverLevel().addFreshEntity(spider);
        }
    }
}

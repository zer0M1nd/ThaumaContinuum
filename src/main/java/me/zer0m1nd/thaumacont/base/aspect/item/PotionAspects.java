package me.zer0m1nd.thaumacont.base.aspect.item;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.registries.ForgeRegistries;
import me.zer0m1nd.thaumacont.base.ThaumaContinuum;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;
import me.zer0m1nd.thaumacont.base.aspect.AspectCatalog;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;
import me.zer0m1nd.thaumacont.base.aspect.recipe.RecipeAspectData.Key;

public  class PotionAspects {
    public static final String LEGACY_METADATA_TAG = "tc4_legacy_potion_metadata";
    private static volatile PotionAspectData data;
    private static final Map<String, String> EFFECT_ASPECTS = new ConcurrentHashMap<>(Map.ofEntries(
            Map.entry("minecraft:speed", "motus"),
            Map.entry("minecraft:slowness", "vinculum"),
            Map.entry("minecraft:haste", "instrumentum"),
            Map.entry("minecraft:mining_fatigue", "vinculum"),
            Map.entry("minecraft:strength", "telum"),
            Map.entry("minecraft:instant_health", "sano"),
            Map.entry("minecraft:instant_damage", "mortuus"),
            Map.entry("minecraft:jump_boost", "volatus"),
            Map.entry("minecraft:nausea", "alienis"),
            Map.entry("minecraft:regeneration", "sano"),
            Map.entry("minecraft:resistance", "tutamen"),
            Map.entry("minecraft:water_breathing", "aer"),
            Map.entry("minecraft:invisibility", "sensus"),
            Map.entry("minecraft:blindness", "tenebrae"),
            Map.entry("minecraft:night_vision", "sensus"),
            Map.entry("minecraft:hunger", "fames"),
            Map.entry("minecraft:weakness", "mortuus"),
            Map.entry("minecraft:poison", "venenum"),
            Map.entry("minecraft:wither", "mortuus"),
            Map.entry("minecraft:health_boost", "victus"),
            Map.entry("minecraft:absorption", "tutamen"),
            Map.entry("minecraft:saturation", "fames"),
            Map.entry("minecraft:glowing", "lux"),
            Map.entry("minecraft:levitation", "volatus"),
            Map.entry("minecraft:luck", "lucrum"),
            Map.entry("minecraft:unluck", "perditio"),
            Map.entry("minecraft:slow_falling", "volatus"),
            Map.entry("minecraft:conduit_power", "aqua"),
            Map.entry("minecraft:dolphins_grace", "motus"),
            Map.entry("minecraft:bad_omen", "alienis"),
            Map.entry("minecraft:hero_of_the_village", "humanus"),
            Map.entry("minecraft:darkness", "tenebrae")
    ));
    private PotionAspects() {}
    public static void registerEffectAspect(ResourceLocation effectId, String aspectTag) {
        if (effectId != null && aspectTag != null && !aspectTag.isEmpty()) EFFECT_ASPECTS.put(effectId.toString(), aspectTag);
    }
    public static String aspectForEffect(MobEffect effect) {
        var id = ForgeRegistries.MOB_EFFECTS.getKey(effect);
        if (id != null) {
            String mapped = EFFECT_ASPECTS.get(id.toString());
            if (mapped != null) return mapped;
            String path = id.getPath();
            if (path.contains("fire") || path.contains("burn") || path.contains("flame") || path.contains("lava") || path.contains("ignite")) return "ignis";
            if (path.contains("frost") || path.contains("cold") || path.contains("freeze") || path.contains("chill") || path.contains("ice")) return "gelum";
            if (path.contains("water") || path.contains("swim") || path.contains("aqua") || path.contains("drown") || path.contains("breath")) return "aqua";
            if (path.contains("fly") || path.contains("flight") || path.contains("levit") || path.contains("wing") || path.contains("feather") || path.contains("gravity")) return "volatus";
            if (path.contains("speed") || path.contains("haste") || path.contains("swift") || path.contains("dash") || path.contains("step") || path.contains("reach")) return "motus";
            if (path.contains("slow") || path.contains("root") || path.contains("stun") || path.contains("bind") || path.contains("snare") || path.contains("paraly")) return "vinculum";
            if (path.contains("heal") || path.contains("regen") || path.contains("vital") || path.contains("cure") || path.contains("purif") || path.contains("life")) return "sano";
            if (path.contains("poison") || path.contains("venom") || path.contains("toxic") || path.contains("acid") || path.contains("corros")) return "venenum";
            if (path.contains("wither") || path.contains("death") || path.contains("bleed") || path.contains("necrotic") || path.contains("decay") || path.contains("blight")) return "mortuus";
            if (path.contains("strength") || path.contains("attack") || path.contains("damage") || path.contains("fury") || path.contains("rage") || path.contains("berserk") || path.contains("crit") || path.contains("sunder")) return "telum";
            if (path.contains("shield") || path.contains("armor") || path.contains("resist") || path.contains("guard") || path.contains("ward") || path.contains("absorb") || path.contains("protect") || path.contains("iron")) return "tutamen";
            if (path.contains("sight") || path.contains("vision") || path.contains("sense") || path.contains("invis") || path.contains("true_sight") || path.contains("scry")) return "sensus";
            if (path.contains("dark") || path.contains("blind") || path.contains("shadow") || path.contains("night") || path.contains("umbral")) return "tenebrae";
            if (path.contains("light") || path.contains("glow") || path.contains("radiant") || path.contains("sun") || path.contains("lumin")) return "lux";
            if (path.contains("mana") || path.contains("magic") || path.contains("arcane") || path.contains("spell") || path.contains("flux")) return "praecantatio";
            if (path.contains("luck") || path.contains("greed") || path.contains("wealth") || path.contains("xp") || path.contains("knowledge") || path.contains("insight")) return "lucrum";
            if (path.contains("soul") || path.contains("spirit") || path.contains("ghost") || path.contains("spectral")) return "spiritus";
            if (path.contains("ender") || path.contains("warp") || path.contains("void") || path.contains("portal") || path.contains("blink") || path.contains("teleport")) return "alienis";
            if (path.contains("hunger") || path.contains("satiat") || path.contains("feed") || path.contains("nourish") || path.contains("comfort")) return "fames";
            if (path.contains("lightning") || path.contains("shock") || path.contains("storm") || path.contains("charge") || path.contains("energy") || path.contains("power")) return "potentia";
            if (path.contains("taint") || path.contains("corrupt")) return "vitium";
            if (path.contains("mind") || path.contains("wisdom") || path.contains("scholar") || path.contains("comprehen")) return "cognitio";
            if (path.contains("mine") || path.contains("dig") || path.contains("break")) return "perfodio";
        }
        return switch (effect.getCategory()) {
            case BENEFICIAL -> "sano";
            case HARMFUL -> "venenum";
            case NEUTRAL -> "permutatio";
        };
    }
    public static boolean isModernPotionItem(ItemStack stack) {
        return stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION) || stack.is(Items.TIPPED_ARROW);
    }
    public static AspectAmounts resolveModern(ItemStack stack, AspectCatalog catalog) {
        var result = new AspectAmounts();
        if (stack.is(Items.TIPPED_ARROW)) {
            result.merge(catalog.require("telum"), 1);
            result.merge(catalog.require("volatus"), 1);
            result.merge(catalog.require("arbor"), 1);
        } else {
            result.merge(catalog.require("aqua"), 1);
            if (stack.is(Items.SPLASH_POTION)) result.merge(catalog.require("perditio"), 2);
            else if (stack.is(Items.LINGERING_POTION)) {
                result.merge(catalog.require("perditio"), 2);
                result.merge(catalog.require("alienis"), 2);
            }
        }
        var potion = PotionUtils.getPotion(stack);
        if (potion == Potions.AWKWARD) result.merge(catalog.require("praecantatio"), 1);
        else if (potion == Potions.THICK) result.merge(catalog.require("lux"), 1);
        else if (potion == Potions.MUNDANE) result.merge(catalog.require("potentia"), 1);
        var effects = PotionUtils.getMobEffects(stack);
        boolean arrow = stack.is(Items.TIPPED_ARROW);
        for (MobEffectInstance inst : effects) {
            int level = Math.max(1, inst.getAmplifier() + 1);
            int magic = arrow ? Math.max(1, level) : level * 2;
            int main = arrow ? Math.max(1, level * 2) : level * 3;
            result.merge(catalog.require("praecantatio"), magic);
            var id = ForgeRegistries.MOB_EFFECTS.getKey(inst.getEffect());
            if (id != null && id.toString().equals("minecraft:fire_resistance")) {
                result.merge(catalog.require("tutamen"), Math.max(1, level));
                result.merge(catalog.require("ignis"), arrow ? level : level * 2);
            } else {
                String tag = aspectForEffect(inst.getEffect());
                catalog.find(tag).ifPresent(a -> result.merge(a, main));
            }
        }
        var capped = new AspectAmounts();
        result.view().forEach((aspect, amount) -> capped.merge(aspect, Math.min(64, amount)));
        return capped;
    }
    public static String modernIdentity(ItemStack stack) {
        var itemId = ForgeRegistries.ITEMS.getKey(stack.getItem()).toString();
        var potionId = ForgeRegistries.POTIONS.getKey(PotionUtils.getPotion(stack));
        var custom = PotionUtils.getCustomEffects(stack);
        if (custom.isEmpty()) return "modern:potion:" + itemId + ":" + (potionId == null ? "empty" : potionId);
        var sb = new StringBuilder("modern:potion:").append(itemId).append(':').append(potionId == null ? "empty" : potionId);
        custom.stream().sorted((a, b) -> {
            var ka = String.valueOf(ForgeRegistries.MOB_EFFECTS.getKey(a.getEffect()));
            var kb = String.valueOf(ForgeRegistries.MOB_EFFECTS.getKey(b.getEffect()));
            int cmp = ka.compareTo(kb);
            return cmp != 0 ? cmp : Integer.compare(a.getAmplifier(), b.getAmplifier());
        }).forEach(e -> sb.append('|').append(ForgeRegistries.MOB_EFFECTS.getKey(e.getEffect())).append('@').append(e.getAmplifier()));
        return sb.toString();
    }
    public static void addReloadListener(AddReloadListenerEvent event) { event.addListener(new Reload()); }
    public static void stopped(ServerStoppedEvent event) { data = null; }
    public static PotionAspectData data() {
        var current = data;
        if (current == null) throw new IllegalStateException("Potion aspect definitions have not loaded");
        return current;
    }
    public static AspectAmounts decorate(Key key, AspectAmounts amounts) {
        if (!key.item().equals("minecraft:potion")) return amounts;
        return new PotionAspectRules(data().definitions(), TCAspects.catalog()).decorate(key, amounts);
    }
    public static Optional<Key> key(ItemStack stack) {
        if((!stack.is(Items.POTION)&&!stack.is(Items.SPLASH_POTION))||!stack.hasTag())return Optional.empty();
        return key(stack,data());
    }
    public static Optional<Key> key(ItemStack stack,PotionAspectData current) {
        if (!stack.is(Items.POTION) && !stack.is(Items.SPLASH_POTION)) return Optional.empty();
        if (!stack.hasTag()) return Optional.empty();
        if (stack.getTag().contains("CustomPotionEffects", Tag.TAG_LIST) && !stack.getTag().getList("CustomPotionEffects", Tag.TAG_COMPOUND).isEmpty()) return Optional.empty();
        var potion = ResourceLocation.tryParse(stack.getTag().getString("Potion"));
        if (potion == null) return Optional.empty();
        var variant = new PotionAspectData.Variant(ForgeRegistries.ITEMS.getKey(stack.getItem()).toString(), potion.toString());
        Integer preserved = stack.getTag().contains(LEGACY_METADATA_TAG, Tag.TAG_INT) ? stack.getTag().getInt(LEGACY_METADATA_TAG) : null;
        Integer metadata = current.metadata(variant, preserved);
        return metadata == null ? Optional.empty() : Optional.of(new Key("minecraft:potion", metadata));
    }
    private static  class Reload extends SimpleJsonResourceReloadListener {
        Reload() { super(new Gson(), "potion_aspects"); }
        @Override protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            var id = new ResourceLocation(ThaumaContinuum.MOD_ID, "legacy");
            if (files.size() != 1 || !files.containsKey(id)) throw new IllegalArgumentException("Expected one complete legacy potion definition");
            var candidate = PotionAspectJson.decode(files.get(id));
            for (var entry : candidate.represented().entrySet()) {
                var variant = entry.getValue();
                if (!variant.item().equals("minecraft:potion") && !variant.item().equals("minecraft:splash_potion")) throw new IllegalArgumentException("Unsupported potion item");
                if (!ForgeRegistries.POTIONS.containsKey(new ResourceLocation(variant.potion()))) throw new IllegalArgumentException("Unknown potion type");
                if (candidate.definitions().get(entry.getKey()).splash() != variant.item().equals("minecraft:splash_potion")) throw new IllegalArgumentException("Potion splash identity mismatch");
            }
            data = candidate;
            me.zer0m1nd.thaumacont.base.aspect.sync.ServerAspectData.capture("potion_aspects",files);
            ThaumaContinuum.LOGGER.info("Loaded {} legacy potion definitions and {} standard modern potion variants", candidate.definitions().size(), candidate.defaults().size());
        }
    }
}

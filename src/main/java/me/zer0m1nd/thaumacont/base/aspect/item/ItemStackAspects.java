package me.zer0m1nd.thaumacont.base.aspect.item;

import me.zer0m1nd.thaumacont.base.migration.ScanKeyMigration;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.registries.ForgeRegistries;
import me.zer0m1nd.thaumacont.base.ThaumaContinuum;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;
import me.zer0m1nd.thaumacont.base.aspect.recipe.RecipeAspectData.Key;

/** Legacy stack values and identities. TC containers and wands integrate with their complete item implementations. */
public  class ItemStackAspects {
    private static volatile ItemAspectResolver equipment;
    private record ServerSplitCache(
            ItemBaseAspectSession session,
            ItemAspectResolver direct,
            ItemAspectResolver equipment,
            me.zer0m1nd.thaumacont.base.aspect.editor.AspectOverrides overrides,
            java.util.concurrent.ConcurrentHashMap<net.minecraft.world.item.Item, Optional<StackAspectBonuses.Split>> tagless,
            java.util.concurrent.ConcurrentHashMap<net.minecraft.nbt.CompoundTag, Optional<StackAspectBonuses.Split>> tagged) {}
    private static volatile ServerSplitCache serverCache;
    private static volatile int providerRecursionDepth;
    private static final ThreadLocal<Integer> IN_PROVIDER = ThreadLocal.withInitial(() -> 0);
    private ItemStackAspects() {}
    public static void addReloadListener(AddReloadListenerEvent event) { event.addListener(new Reload()); }
    public static void stopped(ServerStoppedEvent event) { equipment = null; serverCache = null; }
    public static void tagsUpdated() { var current=equipment;if(current!=null)current.clearTagCache(); serverCache = null; }
    public static Optional<AspectAmounts> resolve(ItemStack stack) { return resolve(stack,ItemAspectAccess.SERVER); }
    public static Optional<AspectAmounts> resolve(ItemStack stack,ItemAspectAccess access) { return resolve(stack,access,false); }
    /** Scan rewards grant intrinsic aspects only, excluding enchantments, stored essentia, and tool modifiers. */
    public static Optional<AspectAmounts> resolveForScan(ItemStack stack) { return resolve(stack,ItemAspectAccess.SERVER,true); }
    public static Optional<StackAspectBonuses.Split> resolveSplit(ItemStack stack) { return resolveSplit(stack,ItemAspectAccess.SERVER); }
    public static Optional<StackAspectBonuses.Split> resolveSplit(ItemStack stack,ItemAspectAccess access) {
        if (stack.isEmpty()) return Optional.empty();
        if (access == ItemAspectAccess.SERVER && IN_PROVIDER.get() == 0) {
            try {
                var session = access.baseSession();
                var direct = access.direct();
                var equip = access.equipment();
                var over = access.overrides();
                var holder = serverCache;
                if (holder == null || holder.session() != session || holder.direct() != direct || holder.equipment() != equip || holder.overrides() != over) {
                    synchronized (ItemStackAspects.class) {
                        holder = serverCache;
                        if (holder == null || holder.session() != session || holder.direct() != direct || holder.equipment() != equip || holder.overrides() != over) {
                            holder = new ServerSplitCache(session, direct, equip, over,
                                    new java.util.concurrent.ConcurrentHashMap<>(4096),
                                    new java.util.concurrent.ConcurrentHashMap<>(1024));
                            serverCache = holder;
                        }
                    }
                }
                var item = stack.getItem();
                if (!stack.hasTag() && !(item instanceof me.zer0m1nd.thaumacont.base.content.StoredAspectItem) && !(item instanceof me.zer0m1nd.thaumacont.base.content.CastingWandItem)) {
                    var hit = holder.tagless().get(item);
                    if (hit != null) return copySplit(hit);
                    IN_PROVIDER.set(1);
                    try {
                        var computed = computeSplit(stack, access);
                        holder.tagless().putIfAbsent(item, computed);
                        return copySplit(computed);
                    } finally { IN_PROVIDER.set(0); }
                }
                var cacheKey = ItemAspectCache.key(stack, access);
                if (cacheKey.sizeInBytes() <= 65536) {
                    var hit = holder.tagged().get(cacheKey);
                    if (hit != null) return copySplit(hit);
                    IN_PROVIDER.set(1);
                    try {
                        var computed = computeSplit(stack, access);
                        if (holder.tagged().size() < 65536) holder.tagged().putIfAbsent(cacheKey, computed);
                        return copySplit(computed);
                    } finally { IN_PROVIDER.set(0); }
                }
            } catch (IllegalStateException notLoadedYet) {
                // Fall through during early unit test / bootstrap before all server resolvers exist.
            }
        }
        return computeSplit(stack, access);
    }
    private static Optional<StackAspectBonuses.Split> copySplit(Optional<StackAspectBonuses.Split> cached) {
        return cached.map(s -> new StackAspectBonuses.Split(s.intrinsic(), s.extra()));
    }
    private static Optional<StackAspectBonuses.Split> computeSplit(ItemStack stack,ItemAspectAccess access) {
        var filled = ContainerItemAspects.filled(stack);
        if (filled != null) return Optional.of(filled.limitTypes(access.catalog(),10));
        var raw = resolveSplitUncapped(stack,access);
        var overrides = access.overrides();
        if (overrides == me.zer0m1nd.thaumacont.base.aspect.editor.AspectOverrides.EMPTY) {
            return raw.map(split -> split.limitTypes(access.catalog(),10));
        }
        String id = ForgeRegistries.ITEMS.getKey(stack.getItem()).toString();
        var rules = overrides.match("item",id,t -> stack.is(net.minecraft.tags.ItemTags.create(ResourceLocation.parse(t))),stack.getTag());
        if (rules.isEmpty()) return raw.map(split -> split.limitTypes(access.catalog(),10));
        var overriddenIntrinsic = me.zer0m1nd.thaumacont.base.aspect.editor.AspectOverrides.apply(rules,
                () -> raw.map(StackAspectBonuses.Split::intrinsic),access.catalog());
        var extra = raw.map(StackAspectBonuses.Split::extra).orElseGet(AspectAmounts::new);
        if (overriddenIntrinsic.isEmpty() && extra.isEmpty()) return Optional.empty();
        return Optional.of(new StackAspectBonuses.Split(overriddenIntrinsic.orElseGet(AspectAmounts::new), extra)
                .limitTypes(access.catalog(),10));
    }
    public static Optional<AspectAmounts> resolve(ItemStack stack,ItemAspectAccess access,boolean scanning) {
        var split = resolveSplit(stack,access);
        if (split.isEmpty()) return Optional.empty();
        return Optional.of(scanning ? split.get().intrinsic() : split.get().total());
    }
    private static Optional<StackAspectBonuses.Split> resolveSplitUncapped(ItemStack stack,ItemAspectAccess access) {
        var bonuses = new StackAspectBonuses(access.catalog());
        var extension = me.zer0m1nd.thaumacont.base.api.aspects.ItemAspectProviders.resolve(new me.zer0m1nd.thaumacont.base.api.aspects.ItemAspectProviders.Query(stack,access,false));
        if (extension.handled()) {
            return extension.split().map(split -> bonuses.withEnchantments(split, enchantments(stack)));
        }
        if (!stack.isEmpty()) {
            var id = ForgeRegistries.ITEMS.getKey(stack.getItem()).toString();
            var edited = access.direct().editorOverride(id,tag->stack.is(net.minecraft.tags.ItemTags.create(new ResourceLocation(tag))),stack.getTag());
            if (edited.isPresent()) {
                var contained = stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.StoredAspectItem container ? container.storedAspects(stack) : null;
                return Optional.of(bonuses.split(edited.get(), contained, null, enchantments(stack)));
            }
            if (access.direct().hasNbtRules(id)) {
                java.util.function.Predicate<String> tags=tag->stack.is(net.minecraft.tags.ItemTags.create(new ResourceLocation(tag)));
                var base=access.direct().resolve(id,tags,stack.getTag()).orElseGet(AspectAmounts::new);
                var contained=stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.StoredAspectItem container?container.storedAspects(stack):null;
                var bonus=access.equipment().resolve(id,tags,stack.getTag()).orElse(null);
                return Optional.of(bonuses.split(base,contained,bonus,enchantments(stack)));
            }
        }
        if (stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.CastingWandItem wand) {
            var id = ForgeRegistries.ITEMS.getKey(stack.getItem()).toString();
            var base = access.baseSession().base(id, new Key("Thaumcraft:WandCasting", wand.legacyMetadata(stack))).orElseGet(AspectAmounts::new).copy();
            int value = wand.rod(stack).craftCost + wand.cap(stack).craftCost;
            base.merge(access.catalog().require("praecantatio"), Math.min(64, value / 2));
            base.merge(access.catalog().require("instrumentum"), Math.min(64, value / 3));
            return Optional.of(bonuses.split(base, null, null, enchantments(stack)));
        }
        if (PotionAspects.isModernPotionItem(stack)) {
            var legacyKey = access.potionKey(stack);
            if (legacyKey.isPresent()) {
                return Optional.of(bonuses.split(access.recipeObject(legacyKey.get()), null, null, enchantments(stack)));
            }
            return Optional.of(bonuses.split(PotionAspects.resolveModern(stack, access.catalog()), null, null, enchantments(stack)));
        }
        if (stack.is(Items.FILLED_MAP) || stack.getItem() instanceof SpawnEggItem || stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.EssentiaMirrorItem || stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.ItemMirrorItem || stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.SinisterStoneItem) {
            String id = ForgeRegistries.ITEMS.getKey(stack.getItem()).toString();
            var legacy = identity(stack,access);
            if (legacy.isPresent()) {
                return Optional.of(bonuses.split(access.baseSession().base(id, legacy.get()).orElse(null), null, null, enchantments(stack)));
            }
            return ordinarySplit(stack,access);
        }
        return ordinarySplit(stack,access);
    }
    public static Optional<Key> identity(ItemStack stack) { return identity(stack,ItemAspectAccess.SERVER); }
    public static Optional<Key> identity(ItemStack stack,ItemAspectAccess access) {
        if (stack.isEmpty()) return Optional.empty();
        if (stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.SinisterStoneItem) return Optional.of(new Key("Thaumcraft:ItemCompassStone",me.zer0m1nd.thaumacont.base.content.SinisterStoneItem.legacyMetadata(stack)));
        if (stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.ItemMirrorItem) return Optional.of(new Key("Thaumcraft:blockMirror",me.zer0m1nd.thaumacont.base.content.ItemMirrorItem.legacyMetadata(stack)));
        if (stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.EssentiaMirrorItem)
            return Optional.of(new Key("Thaumcraft:blockMirror",me.zer0m1nd.thaumacont.base.content.EssentiaMirrorItem.legacyMetadata(stack)));
        if (stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.CastingWandItem wand) return Optional.of(new Key("Thaumcraft:WandCasting", wand.legacyMetadata(stack)));
        if (stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION)) return access.potionKey(stack);
        String id = ForgeRegistries.ITEMS.getKey(stack.getItem()).toString();
        return Optional.ofNullable(access.identity().stackKey(id,
                stack.is(Items.FILLED_MAP) ? MapItem.getMapId(stack) : null, access.spawnEggs()));
    }
    public static OptionalInt scanHash(ItemStack stack) { return scanHash(stack,ItemAspectAccess.SERVER); }
    public static OptionalInt scanHash(ItemStack stack,ItemAspectAccess access) {
        if(!stack.isEmpty()) {
            String id=ForgeRegistries.ITEMS.getKey(stack.getItem()).toString();
            java.util.function.Predicate<String> tags=tag->stack.is(net.minecraft.tags.ItemTags.create(new ResourceLocation(tag)));
            String base=access.direct().nbtIdentity(id,tags,stack.getTag()),bonus=access.equipment().nbtIdentity(id,tags,stack.getTag());
            var variant=access.overrides().match("item",id,tags,stack.getTag()).stream()
                    .filter(rule -> !rule.nbt().isEmpty()).map(rule -> rule.nbt().canonical()).distinct().sorted().toList();
            if (!variant.isEmpty()) return OptionalInt.of(ScanKeyMigration.registryHash(id,
                    ":nbt:" + base + ":bonus:" + bonus + ":override:" + variant));
            if (!base.isEmpty() || !bonus.isEmpty()) return OptionalInt.of(
                    ScanKeyMigration.registryHash(id, ":nbt:" + base + ":bonus:" + bonus));
        }
        var key = identity(stack,access);
        if (key.isPresent()) return OptionalInt.of(access.identity().scanHash(key.get()));
        if (stack.isEmpty()) return OptionalInt.empty();
        String id = ForgeRegistries.ITEMS.getKey(stack.getItem()).toString();
        return access.direct().contains(id) || !enchantments(stack).isEmpty()
                ? OptionalInt.of(ScanKeyMigration.registryHash(id, ":-1")) : OptionalInt.empty();
    }
    public static Optional<AspectAmounts> ordinary(ItemStack stack) { return ordinary(stack,ItemAspectAccess.SERVER); }
    public static Optional<AspectAmounts> ordinary(ItemStack stack,ItemAspectAccess access) {
        var filled = ContainerItemAspects.filled(stack);
        return (filled == null ? ordinarySplit(stack, access) : Optional.of(filled))
                .map(split -> split.limitTypes(access.catalog(),10).total());
    }
    private static Optional<StackAspectBonuses.Split> ordinarySplit(ItemStack stack,ItemAspectAccess access) {
        if (stack.isEmpty()) return Optional.empty();
        var current = access.equipment();
        if (current == null) throw new IllegalStateException("Equipment aspect data has not loaded");
        var id = ForgeRegistries.ITEMS.getKey(stack.getItem()).toString();
        var session = access.baseSession();
        var enchantments = enchantments(stack);
        var contained = stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.StoredAspectItem container ? container.storedAspects(stack) : null;
        boolean hasContained = contained != null && !contained.isEmpty();
        if (session.identity().recipeKey(id) == null && !session.hasCraftingItem(id) && !access.direct().contains(id) && !current.contains(id) && enchantments.isEmpty() && !hasContained) return Optional.empty();
        return Optional.of(new StackAspectBonuses(access.catalog()).split(session.base(id).orElse(null), contained,
                current.resolve(id, tag -> stack.is(net.minecraft.tags.ItemTags.create(new ResourceLocation(tag))),stack.getTag()).orElse(null), enchantments));
    }

    public static ItemAspectResolver equipmentResolver(){
        var current=equipment;if(current==null)throw new IllegalStateException("Equipment aspect data has not loaded");return current;
    }
    private static List<StackAspectBonuses.EnchantmentContribution> enchantments(ItemStack stack) {
        var levels = new ArrayList<StackAspectBonuses.EnchantmentContribution>();
        if (stack.hasTag()) {
            String label = stack.is(Items.ENCHANTED_BOOK) ? "StoredEnchantments" : "Enchantments";
            var entries = stack.getTag().getList(label, Tag.TAG_COMPOUND);
            for (int i = 0; i < entries.size(); i++) {
                var entry = entries.getCompound(i);
                var id = ResourceLocation.tryParse(entry.getString("id"));
                short level = entry.getShort("lvl");
                if (id != null && level > 0 && ForgeRegistries.ENCHANTMENTS.containsKey(id))
                    levels.add(new StackAspectBonuses.EnchantmentContribution(
                            me.zer0m1nd.thaumacont.base.api.aspects.EnchantmentAspects.special(id.toString()), level));
            }
        }
        return List.copyOf(levels);
    }
    private static  class Reload extends SimpleJsonResourceReloadListener {
        Reload() { super(new Gson(), "item_bonus_aspects"); }
        @Override protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            var rules = new ArrayList<ItemAspectRule>();
            files.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> rules.addAll(ItemAspectJson.decodeKnown(entry.getValue(), TCAspects.catalog(), AspectRegistryTargets::item)));
            equipment = new ItemAspectResolver(rules,TCAspects.catalog(),true,me.zer0m1nd.thaumacont.base.aspect.recipe.InferenceLimits.server(),AspectRegistryTargets.itemTags());
            me.zer0m1nd.thaumacont.base.aspect.sync.ServerAspectData.capture("item_bonus_aspects",files);
            ThaumaContinuum.LOGGER.info("Loaded {} legacy equipment aspect bonus rules", equipment.ruleCount());
        }
    }
}

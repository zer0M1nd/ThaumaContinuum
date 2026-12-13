package me.zer0m1nd.thaumacont.base.aspect.item;

import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.*;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;
import me.zer0m1nd.thaumacont.base.aspect.entity.EntityAspects;
import me.zer0m1nd.thaumacont.base.aspect.entity.EntityFacts;
import me.zer0m1nd.thaumacont.base.api.aspects.ItemAspectProviders;

/** Stack-dependent vanilla rules and entity-based spawn egg fallbacks. */
public final class VanillaStackAspects {
    private VanillaStackAspects() {}

    public static void register() {
        String id = "thaumacontinuum:vanilla_stack_aspects";
        ItemAspectProviders.register(id, 10, query -> resolve(query.stack(), query.access()));
        ItemAspectProviders.registerCacheKey(id, 10, VanillaStackAspects::cacheKey);
        ItemAspectProviders.registerScanIdentity(id, 10, stack -> {
            if (stack.is(Items.SUSPICIOUS_STEW) && stack.hasTag()) {
                var effects = stack.getTag().getList("Effects", Tag.TAG_COMPOUND);
                if (!effects.isEmpty()) return Optional.of("modern:stew:" + effects.getCompound(0).getInt("EffectId"));
            }
            return Optional.empty();
        });
    }

    private static void cacheKey(ItemStack stack, CompoundTag key) {
        var tag = stack.getTag();
        if (tag == null) return;
        String field;
        if (stack.is(Items.SUSPICIOUS_STEW)) field = "Effects";
        else if (stack.is(Items.FIREWORK_ROCKET)) field = "Fireworks";
        else if (stack.is(Items.FIREWORK_STAR)) field = "Explosion";
        else if (stack.is(Items.GOAT_HORN)) field = "instrument";
        else if (stack.getItem() instanceof SpawnEggItem) {
            var entity = tag.getCompound("EntityTag");
            if (entity.contains("id", Tag.TAG_STRING)) key.putString("spawn_egg_entity", entity.getString("id"));
            return;
        } else return;
        if (tag.contains(field)) key.put(field, tag.get(field).copy());
    }

    private static boolean deriveEgg(ItemStack stack, ItemAspectAccess access) {
        var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null || access.direct().contains(id.toString())) return false;
        return id.getNamespace().equals("minecraft") || id.getNamespace().equals("thaumacontinuum")
                || ModList.get().isLoaded("thaumacont_omniverse");
    }

    private static ItemAspectProviders.Resolution resolve(ItemStack stack, ItemAspectAccess access) {
        var catalog = access.catalog();
        if (stack.is(Items.SUSPICIOUS_STEW)) {
            var intrinsic = new AspectAmounts();
            intrinsic.add(catalog.require("fames"), 2);
            intrinsic.add(catalog.require("herba"), 2);
            intrinsic.add(catalog.require("arbor"), 1);
            if (stack.hasTag() && stack.getTag().contains("Effects", Tag.TAG_LIST)) {
                var list = stack.getTag().getList("Effects", Tag.TAG_COMPOUND);
                for (int i = 0; i < list.size(); i++) {
                    int effId = list.getCompound(i).getInt("EffectId");
                    MobEffect effect = MobEffect.byId(effId);
                    if (effect != null) {
                        intrinsic.add(catalog.require(PotionAspects.aspectForEffect(effect)), 2);
                        intrinsic.merge(catalog.require("praecantatio"), 1);
                    }
                }
            }
            return ItemAspectProviders.Resolution.handledSplit(intrinsic, new AspectAmounts());
        }

        if (stack.is(Items.FIREWORK_ROCKET)) {
            int flight = stack.hasTag() && stack.getTag().contains("Fireworks", Tag.TAG_COMPOUND)
                    ? Math.max(1, Math.min(3, stack.getTag().getCompound("Fireworks").getByte("Flight"))) : 1;
            int stars = stack.hasTag() && stack.getTag().contains("Fireworks", Tag.TAG_COMPOUND)
                    ? stack.getTag().getCompound("Fireworks").getList("Explosions", Tag.TAG_COMPOUND).size() : 0;
            var intrinsic = new AspectAmounts();
            intrinsic.add(catalog.require("volatus"), 1 + flight);
            intrinsic.add(catalog.require("ignis"), 1 + flight + stars);
            intrinsic.add(catalog.require("perditio"), flight + stars);
            if (stars > 0) intrinsic.add(catalog.require("lux"), Math.min(8, stars * 2));
            return ItemAspectProviders.Resolution.handledSplit(intrinsic, new AspectAmounts());
        }
        if (stack.is(Items.FIREWORK_STAR)) {
            var intrinsic = new AspectAmounts();
            intrinsic.add(catalog.require("ignis"), 2);
            intrinsic.add(catalog.require("perditio"), 2);
            intrinsic.add(catalog.require("lux"), 2);
            if (stack.hasTag() && stack.getTag().contains("Explosion", Tag.TAG_COMPOUND)) {
                var exp = stack.getTag().getCompound("Explosion");
                if (exp.getBoolean("Flicker")) intrinsic.add(catalog.require("lux"), 2);
                if (exp.getBoolean("Trail")) intrinsic.add(catalog.require("motus"), 2);
                if (exp.getIntArray("Colors").length > 0) intrinsic.add(catalog.require("sensus"), 1);
            }
            return ItemAspectProviders.Resolution.handledSplit(intrinsic, new AspectAmounts());
        }

        if (stack.getItem() instanceof SpawnEggItem egg && deriveEgg(stack, access)) {
            var entityType = egg.getType(stack.getTag());
            var entityKey = entityType == null ? null : ForgeRegistries.ENTITY_TYPES.getKey(entityType);
            var intrinsic = new AspectAmounts();
            if (entityKey != null) {
                if (access instanceof me.zer0m1nd.thaumacont.base.aspect.sync.AspectCalculationData local) {
                    local.entities().preview(entityKey.toString()).ifPresent(intrinsic::add);
                } else {
                    try {
                        var resolver = EntityAspects.resolver();
                        var res = resolver.resolve(new EntityFacts(entityKey.toString(), null, false, false, false, false, true));
                        if (res.isPresent() && !res.get().aspects().isEmpty()) {
                            intrinsic.add(res.get().aspects());
                        } else {
                            resolver.rules().stream()
                                    .filter(r -> r.entity().equals(entityKey.toString()))
                                    .findFirst()
                                    .ifPresent(r -> intrinsic.add(r.amounts(catalog)));
                        }
                    } catch (IllegalStateException ignored) {}
                }
            }
            if (intrinsic.isEmpty()) {
                intrinsic.add(catalog.require("bestia"), 2);
            }
            intrinsic.merge(catalog.require("victus"), 2);
            return ItemAspectProviders.Resolution.handledSplit(intrinsic, new AspectAmounts());
        }

        return ItemAspectProviders.Resolution.pass();
    }
}

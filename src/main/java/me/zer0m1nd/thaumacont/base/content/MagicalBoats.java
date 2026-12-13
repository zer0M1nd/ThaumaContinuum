package me.zer0m1nd.thaumacont.base.content;

import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockSource;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.ChestBoat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.HitResult;

public final class MagicalBoats {
    private MagicalBoats() {}

    public static class Plain extends Boat {
        private final MagicalWood wood;
        public Plain(EntityType<? extends Boat> type, Level level, MagicalWood wood) {
            super(type, level);
            this.wood = wood;
        }
        @Override public Item getDropItem() { return wood.boat.get(); }
        @Override @Nullable public ItemEntity spawnAtLocation(ItemLike drop) {
            // Vanilla's fall-break branch asks its closed Boat.Type enum for the plank.
            return super.spawnAtLocation(drop == getVariant().getPlanks() ? wood.planks() : drop);
        }
    }

    public static class WithChest extends ChestBoat {
        private final MagicalWood wood;
        public WithChest(EntityType<? extends Boat> type, Level level, MagicalWood wood) {
            super(type, level);
            this.wood = wood;
        }
        @Override public Item getDropItem() { return wood.chestBoat.get(); }
        @Override @Nullable public ItemEntity spawnAtLocation(ItemLike drop) {
            return super.spawnAtLocation(drop == getVariant().getPlanks() ? wood.planks() : drop);
        }
    }

    public static class BoatItem extends Item {
        private final Supplier<? extends EntityType<? extends Boat>> entity;
        BoatItem(Supplier<? extends EntityType<? extends Boat>> entity) {
            super(new Properties().stacksTo(1));
            this.entity = entity;
        }

        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            var stack = player.getItemInHand(hand);
            var hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
            if (hit.getType() != HitResult.Type.BLOCK) return InteractionResultHolder.pass(stack);
            var view = player.getBoundingBox().expandTowards(player.getViewVector(1).scale(5)).inflate(1);
            for (var obstacle : level.getEntities(player, view, EntitySelector.NO_SPECTATORS.and(Entity::isPickable))) {
                if (obstacle.getBoundingBox().inflate(obstacle.getPickRadius()).contains(player.getEyePosition()))
                    return InteractionResultHolder.pass(stack);
            }
            var boat = entity.get().create(level);
            if (boat == null) return InteractionResultHolder.fail(stack);
            boat.moveTo(hit.getLocation().x, hit.getLocation().y, hit.getLocation().z, player.getYRot(), 0);
            if (!level.noCollision(boat, boat.getBoundingBox())) return InteractionResultHolder.fail(stack);
            if (!level.isClientSide) {
                if (!level.addFreshEntity(boat)) return InteractionResultHolder.fail(stack);
                level.gameEvent(player, GameEvent.ENTITY_PLACE, hit.getLocation());
                if (!player.getAbilities().instabuild) stack.shrink(1);
            }
            player.awardStat(Stats.ITEM_USED.get(this));
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    static final DefaultDispenseItemBehavior DISPENSE = new DefaultDispenseItemBehavior() {
        @Override protected ItemStack execute(BlockSource source, ItemStack stack) {
            var direction = source.getBlockState().getValue(DispenserBlock.FACING);
            var ahead = source.getPos().relative(direction);
            var level = source.getLevel();
            var boat = ((BoatItem)stack.getItem()).entity.get().create(level);
            if (boat == null) return super.execute(source, stack);
            double lift = boat.canBoatInFluid(level.getFluidState(ahead)) ? 1 : 0;
            if (lift == 0 && (!level.isEmptyBlock(ahead) || !boat.canBoatInFluid(level.getFluidState(ahead.below()))))
                return super.execute(source, stack);
            double offset = .5625 + boat.getBbWidth() / 2;
            boat.moveTo(source.x() + direction.getStepX() * offset, source.y() + direction.getStepY() * 1.125 + lift,
                    source.z() + direction.getStepZ() * offset, direction.toYRot(), 0);
            if (level.addFreshEntity(boat)) stack.shrink(1);
            return stack;
        }
    };
}

package me.zer0m1nd.thaumacont.base.content;

import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;

@GameTestHolder("thaumacontinuum")
@PrefixGameTestTemplate(false)
public class HungryNodeAndGolemPathServerTests {
    private static FakePlayer survivalPlayer(ServerLevel level, BlockPos pos, String name) {
        var player = new FakePlayer(level, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name)) {
            @Override public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) { return false; }
        };
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        player.setHealth(player.getMaxHealth());
        return player;
    }

    private static GolemEntity spawnGolem(ServerLevel level, BlockPos home, Direction face, GolemCoreType core) {
        var golem = TCEntities.GOLEM.get().create(level);
        golem.moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0, 0);
        var config = new GolemConfiguration(GolemMaterial.WOOD, true);
        config.installCore(core);
        golem.state().configure(config);
        golem.state().home(home, face);
        golem.state().owner("PathTest");
        golem.refreshConfiguration();
        golem.setHealth(golem.getMaxHealth());
        golem.setOnGround(true);
        level.addFreshEntity(golem);
        return golem;
    }

    private static void buildPlatformWithPit(ServerLevel level, BlockPos origin) {
        // Clear 9x7x9 region and lay a flat stone platform at y=3 with a 2-block-deep pit at x=5..6, z=4.
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 8; z++) {
                for (int y = 0; y <= 6; y++) {
                    level.setBlock(origin.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
                level.setBlock(origin.offset(x, 0, z), Blocks.STONE.defaultBlockState(), 2);
                boolean pit = (x == 5 || x == 6) && z == 4;
                if (!pit) {
                    level.setBlock(origin.offset(x, 1, z), Blocks.STONE.defaultBlockState(), 2);
                    level.setBlock(origin.offset(x, 2, z), Blocks.STONE.defaultBlockState(), 2);
                }
            }
        }
    }

    @GameTest(template = "wand_test_empty")
    public static void hungryNodeTenSecondDamageGrantsFiveSecondPlayerImmunity(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(3, 3, 3));
        level.setBlock(pos, TCArcane.AURA_NODE.get().defaultBlockState(), 2);
        var node = (AuraNodeBlockEntity) level.getBlockEntity(pos);
        node.configure(new AspectAmounts().add(TCAspects.catalog().require("aer"), 30), AuraNodeType.HUNGRY, null, "hungry-immunity", false);

        var alice = survivalPlayer(level, pos, "HungryAlice");
        var bob = survivalPlayer(level, pos, "HungryBob");
        level.addNewPlayer(alice);
        level.addNewPlayer(bob);
        var item = new ItemEntity(level, pos.getX() + 5.5, pos.getY() + 0.5, pos.getZ() + 0.5, new ItemStack(Items.COBBLESTONE));
        item.setDeltaMovement(Vec3.ZERO);
        level.addFreshEntity(item);
        // Keep Bob outside until tick 100 to verify per-player independence.
        bob.setPos(pos.getX() + 8.5, pos.getY() + 0.5, pos.getZ() + 0.5);

        try {
            int aliceHitsDuringWarmup = 0;
            for (int tick = 0; tick < 200; tick++) {
                if (tick == 100) bob.setPos(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                alice.setHealth(alice.getMaxHealth());
                bob.setHealth(bob.getMaxHealth());
                if (alice.invulnerableTime > 0) alice.invulnerableTime--;
                if (bob.invulnerableTime > 0) bob.invulnerableTime--;
                float before = alice.getHealth();
                node.tick();
                if (alice.getHealth() < before) aliceHitsDuringWarmup++;
                if (tick < 199) {
                    test.assertTrue(!node.hungryPlayers().isImmune(alice.getUUID()),
                            "Alice must not become immune before 10 seconds (tick=" + tick + ")");
                }
            }
            test.assertTrue(aliceHitsDuringWarmup == 20, "Expected 20 vanilla-cadence hits over 10s, got " + aliceHitsDuringWarmup);
            test.assertTrue(node.hungryPlayers().isImmune(alice.getUUID()), "Alice must be immune after 10 seconds of continuous damage");
            test.assertTrue(node.hungryPlayers().remainingImmunityTicks(alice.getUUID()) == 100, "Immunity must last 100 ticks (5s)");
            test.assertTrue(!node.hungryPlayers().isImmune(bob.getUUID()), "Bob must not share Alice's immunity");

            // Sync tag must carry Alice's immunity to client nodes.
            var syncTag = node.getUpdateTag();
            var clientMirror = new AuraNodeBlockEntity(pos, node.getBlockState());
            clientMirror.load(syncTag);
            test.assertTrue(clientMirror.hungryPlayers().isImmune(alice.getUUID()), "Client mirror must receive Alice's immunity");
            test.assertTrue(!clientMirror.hungryPlayers().isImmune(bob.getUUID()), "Client mirror must not mark Bob immune");

            // During the next 100 ticks (5 seconds): Alice takes zero damage, Bob still takes damage, item is still pulled.
            int aliceHitsDuringImmunity = 0;
            int bobHitsDuringAliceImmunity = 0;
            item.setDeltaMovement(Vec3.ZERO);
            for (int tick = 0; tick < 100; tick++) {
                alice.setHealth(alice.getMaxHealth());
                bob.setHealth(bob.getMaxHealth());
                if (alice.invulnerableTime > 0) alice.invulnerableTime--;
                if (bob.invulnerableTime > 0) bob.invulnerableTime--;
                float aliceBefore = alice.getHealth();
                float bobBefore = bob.getHealth();
                node.tick();
                clientMirror.hungryPlayers().tickClient();
                test.assertTrue(clientMirror.hungryPlayers().isImmune(alice.getUUID()), "Client immunity must persist on immune tick " + tick);
                if (alice.getHealth() < aliceBefore) aliceHitsDuringImmunity++;
                if (bob.getHealth() < bobBefore) bobHitsDuringAliceImmunity++;
            }
            test.assertTrue(aliceHitsDuringImmunity == 0, "Alice must take 0 damage during 5-second immunity, got " + aliceHitsDuringImmunity);
            test.assertTrue(bobHitsDuringAliceImmunity > 0, "Bob must continue taking damage during Alice's immunity");
            test.assertTrue(item.getDeltaMovement().x < -0.1, "Non-player item pull must remain active during player immunity");

            // Tick 300: immunity expires and damage resumes for Alice.
            alice.setHealth(alice.getMaxHealth());
            alice.invulnerableTime = 0;
            float beforeResume = alice.getHealth();
            node.tick();
            clientMirror.hungryPlayers().tickClient();
            test.assertTrue(!node.hungryPlayers().isImmune(alice.getUUID()), "Alice immunity must expire after 5 seconds");
            test.assertTrue(!clientMirror.hungryPlayers().isImmune(alice.getUUID()), "Client immunity must expire in lockstep");
            test.assertTrue(alice.getHealth() < beforeResume, "Hungry node must resume damaging Alice after 5 seconds");
        } finally {
            alice.discard();
            bob.discard();
            item.discard();
            level.removeBlock(pos, false);
        }
        test.succeed();
    }

    @GameTest(template = "wand_test_empty")
    public static void hungryNodeInterruptedDamageResetsStreak(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(3, 3, 3));
        level.setBlock(pos, TCArcane.AURA_NODE.get().defaultBlockState(), 2);
        var node = (AuraNodeBlockEntity) level.getBlockEntity(pos);
        node.configure(new AspectAmounts().add(TCAspects.catalog().require("aer"), 30), AuraNodeType.HUNGRY, null, "hungry-reset", false);
        var player = survivalPlayer(level, pos, "HungryReset");
        level.addNewPlayer(player);

        try {
            // 120 ticks inside damage zone, then 20 ticks outside, then 120 ticks inside -> must NOT trigger immunity.
            for (int tick = 0; tick < 120; tick++) {
                player.setHealth(player.getMaxHealth());
                if (player.invulnerableTime > 0) player.invulnerableTime--;
                node.tick();
            }
            player.setPos(pos.getX() + 5.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            for (int tick = 0; tick < 20; tick++) {
                if (player.invulnerableTime > 0) player.invulnerableTime--;
                node.tick();
            }
            test.assertTrue(node.hungryPlayers().continuousDamageTicks(player.getUUID()) == 0, "Leaving damage zone for 1s must clear streak");
            player.setPos(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            for (int tick = 0; tick < 120; tick++) {
                player.setHealth(player.getMaxHealth());
                if (player.invulnerableTime > 0) player.invulnerableTime--;
                node.tick();
            }
            test.assertTrue(!node.hungryPlayers().isImmune(player.getUUID()), "Interrupted damage must not trigger 5s immunity");
        } finally {
            player.discard();
            level.removeBlock(pos, false);
        }
        test.succeed();
    }

    @GameTest(template = "wand_test_empty")
    public static void golemGatherPlansCompleteRoundTripAndSkipsUnreturnablePit(GameTestHelper test) {
        var level = test.getLevel();
        var origin = test.absolutePos(new BlockPos(0, 1, 0));
        buildPlatformWithPit(level, origin);

        var chestPos = origin.offset(2, 3, 4);
        var home = origin.offset(3, 3, 4);
        level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 2);
        var golem = spawnGolem(level, home, Direction.EAST, GolemCoreType.GATHER);

        var pitItemPos = origin.offset(5, 1, 4);
        var flatItemPos = origin.offset(3, 3, 7);
        var pitItem = new ItemEntity(level, pitItemPos.getX() + 0.5, pitItemPos.getY(), pitItemPos.getZ() + 0.5, new ItemStack(Items.DIAMOND, 2));
        pitItem.setNoPickUpDelay();
        pitItem.setOnGround(true);
        level.addFreshEntity(pitItem);

        try {
            // Only the pit item exists: outbound drop is walkable, return is impossible -> must refuse!
            var gather = new GolemGatherGoal(golem);
            golem.tickCount = 5;
            test.assertTrue(!gather.canUse(), "Gather golem must refuse an item in a 2-block pit that cannot return home");

            // Add a returnable item farther away on the flat platform: must skip pit item and plan full round-trip.
            var flatItem = new ItemEntity(level, flatItemPos.getX() + 0.5, flatItemPos.getY(), flatItemPos.getZ() + 0.5, new ItemStack(Items.EMERALD, 3));
            flatItem.setNoPickUpDelay();
            flatItem.setOnGround(true);
            level.addFreshEntity(flatItem);
            try {
                golem.tickCount = 10;
                test.assertTrue(gather.canUse(), "Gather golem must accept the returnable flat-ground item even when a closer pit item exists");
                gather.start();

                var route = new GolemTaskRoute(golem);
                test.assertTrue(route.planItems(List.of(pitItem, flatItem)), "Direct route planning skips pit item");
                test.assertTrue(route.target().equals(flatItemPos), "Work stop must target the flat item, not the pit item");
                // Move golem to the collected stop before advancing to verify the planned return leg executes.
                golem.moveTo(flatItemPos.getX() + 0.5, flatItemPos.getY(), flatItemPos.getZ() + 0.5, 0, 0);
                route.advance();
                test.assertTrue(route.returning(), "Final leg of planned route must be the return-to-home leg");
                var returnPath = route.current().path();
                test.assertTrue(returnPath != null && returnPath.canReach() && returnPath.getEndNode().asBlockPos().equals(home),
                        "Return leg must reach the starting home position");
                // Verify live returnability check rejects a pit coordinate if a ground item rolls into the pit.
                test.assertTrue(!route.canReturnHome(pitItemPos), "Live return check must reject unreturnable pit cell");
                test.assertTrue(route.canReturnHome(flatItemPos), "Live return check must accept returnable platform cell");
                route.clear();
                gather.stop();
            } finally {
                flatItem.discard();
            }
        } finally {
            pitItem.discard();
            golem.discard();
        }
        test.succeed();
    }

    @GameTest(template = "wand_test_empty")
    public static void golemAllowsOneBlockDepressionAndValidHomeSurfaces(GameTestHelper test) {
        var level = test.getLevel();
        var origin = test.absolutePos(new BlockPos(0, 1, 0));
        buildPlatformWithPit(level, origin);

        // Make (5, 4) a 1-block-deep depression (floor at y=1, standing at y=2, platform at y=3): golem can step up 1 block.
        level.setBlock(origin.offset(5, 1, 4), Blocks.STONE.defaultBlockState(), 2);
        var home = origin.offset(3, 3, 4);
        var golem = spawnGolem(level, home, Direction.EAST, GolemCoreType.GATHER);
        var stepItemPos = origin.offset(5, 2, 4);
        var stepItem = new ItemEntity(level, stepItemPos.getX() + 0.5, stepItemPos.getY(), stepItemPos.getZ() + 0.5, new ItemStack(Items.GOLD_INGOT, 1));
        stepItem.setNoPickUpDelay();
        stepItem.setOnGround(true);
        level.addFreshEntity(stepItem);

        try {
            var route = new GolemTaskRoute(golem);
            test.assertTrue(route.planItems(List.of(stepItem)), "1-block-deep depression is returnable and must be accepted");
            route.clear();

            // Verify valid home return planning from an adjacent flat spot onto chest, hungry chest, bottom slab, and wall-mounted chest.
            var from = origin.offset(4, 3, 4);

            // Home on top of regular Chest
            var chestBase = origin.offset(2, 3, 4);
            level.setBlock(chestBase, Blocks.CHEST.defaultBlockState(), 2);
            golem.state().home(chestBase.above(), Direction.UP);
            test.assertTrue(GolemHomeReturn.planToHome(golem, from) != null, "Must return to home on top of regular chest");

            // Home on top of Hungry Chest
            level.setBlock(chestBase, TCArcane.HUNGRY_CHEST.get().defaultBlockState(), 2);
            golem.state().home(chestBase.above(), Direction.UP);
            test.assertTrue(GolemHomeReturn.planToHome(golem, from) != null, "Must return to home on top of hungry chest");

            // Home on top of bottom slab
            level.setBlock(chestBase, Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), 2);
            golem.state().home(chestBase.above(), Direction.UP);
            test.assertTrue(GolemHomeReturn.planToHome(golem, from) != null, "Must return to home on bottom slab");

            // Home on side of wall-mounted chest (1 block above floor)
            level.setBlock(chestBase, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(chestBase.above(), Blocks.CHEST.defaultBlockState(), 2);
            golem.state().home(chestBase.above().east(), Direction.EAST);
            test.assertTrue(GolemHomeReturn.planToHome(golem, from) != null, "Must return to wall-mounted chest home 1 block above floor");
        } finally {
            stepItem.discard();
            golem.discard();
        }
        test.succeed();
    }

    @GameTest(template = "wand_test_empty")
    public static void golemHarvestLumberAndUseRejectUnreturnablePitAndPlanReturn(GameTestHelper test) {
        var level = test.getLevel();
        var origin = test.absolutePos(new BlockPos(0, 1, 0));
        buildPlatformWithPit(level, origin);

        var home = origin.offset(3, 3, 4);
        var pitTarget = origin.offset(5, 1, 4);
        var flatTarget = origin.offset(3, 3, 7);

        // 1. Harvest: mature wheat in pit rejected, mature wheat on flat accepted with return leg.
        level.setBlock(pitTarget.below(), Blocks.FARMLAND.defaultBlockState(), 2);
        level.setBlock(pitTarget, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7), 2);
        var harvester = spawnGolem(level, home, Direction.UP, GolemCoreType.HARVEST);
        try {
            var harvestGoal = new GolemHarvestGoal(harvester);
            harvester.tickCount = 5;
            test.assertTrue(!harvestGoal.canUse(), "Harvest golem must reject mature wheat in an unreturnable 2-block pit");

            level.setBlock(flatTarget.below(), Blocks.FARMLAND.defaultBlockState(), 2);
            level.setBlock(flatTarget, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7), 2);
            harvester.tickCount = 10;
            test.assertTrue(harvestGoal.canUse(), "Harvest golem must accept mature wheat on returnable flat ground");
            harvestGoal.stop();
        } finally {
            harvester.discard();
        }

        // 2. Lumber: 3-block oak tree trunk in pit rejected (cannot climb on top), oak log on flat accepted with return leg.
        level.setBlock(pitTarget, Blocks.OAK_LOG.defaultBlockState(), 2);
        level.setBlock(pitTarget.above(), Blocks.OAK_LOG.defaultBlockState(), 2);
        level.setBlock(pitTarget.above(2), Blocks.OAK_LOG.defaultBlockState(), 2);
        level.setBlock(flatTarget, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(flatTarget.below(), Blocks.STONE.defaultBlockState(), 2);
        var lumber = spawnGolem(level, home, Direction.UP, GolemCoreType.LUMBER);
        try {
            var lumberGoal = new GolemLumberGoal(lumber);
            lumber.tickCount = 5;
            test.assertTrue(!lumberGoal.canUse(), "Lumber golem must reject tree in an unreturnable 2-block pit");

            level.setBlock(flatTarget, Blocks.OAK_LOG.defaultBlockState(), 2);
            lumber.tickCount = 10;
            test.assertTrue(lumberGoal.canUse(), "Lumber golem must accept log on returnable flat ground");
            lumberGoal.stop();
        } finally {
            lumber.discard();
            level.setBlock(pitTarget.above(), Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(pitTarget.above(2), Blocks.AIR.defaultBlockState(), 2);
        }

        // 3. Use: marked lever in pit rejected, marked lever on flat accepted with return leg.
        var leverState = Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR);
        level.setBlock(pitTarget, leverState, 2);
        level.setBlock(flatTarget, Blocks.AIR.defaultBlockState(), 2);
        var user = spawnGolem(level, home, Direction.UP, GolemCoreType.USE);
        try {
            user.markers().replace(List.of(new GolemMarker(pitTarget, level.dimension().location(), Direction.UP, (byte) -1)));
            var useGoal = new GolemUseItemGoal(user);
            user.tickCount = 10;
            test.assertTrue(!useGoal.canUse(), "Use golem must reject marked block in an unreturnable 2-block pit");

            level.setBlock(flatTarget, leverState, 2);
            user.markers().replace(List.of(
                    new GolemMarker(pitTarget, level.dimension().location(), Direction.UP, (byte) -1),
                    new GolemMarker(flatTarget, level.dimension().location(), Direction.UP, (byte) -1)));
            user.tickCount = 20;
            test.assertTrue(useGoal.canUse(), "Use golem must accept returnable marked block while skipping pit marker");
            useGoal.stop();
        } finally {
            user.discard();
        }
        test.succeed();
    }

    @GameTest(template = "wand_test_empty")
    public static void golemTeleportsHomeWhenReturnPathIsUnreachable(GameTestHelper test) {
        var level = test.getLevel();
        var origin = test.absolutePos(new BlockPos(0, 1, 0));
        buildPlatformWithPit(level, origin);

        var home = origin.offset(3, 3, 4);
        var pitPos = origin.offset(5, 1, 4);

        // Case A: GolemReturnHomeGoal teleports a golem trapped in a 2-block pit (even within 3 blocks of home).
        var trapped = spawnGolem(level, home, Direction.UP, GolemCoreType.GATHER);
        trapped.moveTo(pitPos.getX() + 0.5, pitPos.getY(), pitPos.getZ() + 0.5, 0, 0);
        trapped.setOnGround(true);
        try {
            var returnGoal = new GolemReturnHomeGoal(trapped);
            boolean started = false;
            for (int attempt = 0; attempt < 20 && !started; attempt++) {
                started = returnGoal.canUse();
            }
            test.assertTrue(started, "GolemReturnHomeGoal must activate for golem trapped in nearby 2-block pit");
            returnGoal.start();
            for (int tick = 0; tick < GolemHomeReturn.GROUNDED_UNREACHABLE_TICKS + 2; tick++) {
                returnGoal.tick();
            }
            test.assertTrue(trapped.blockPosition().equals(home),
                    "Trapped golem must teleport back to home; actual=" + trapped.blockPosition() + " expected=" + home);
            returnGoal.stop();
        } finally {
            trapped.discard();
        }

        // Case B: Mid-return obstruction during GolemTaskRoute return leg triggers teleport back to home with cargo intact.
        var worker = spawnGolem(level, home, Direction.UP, GolemCoreType.GATHER);
        var flatPos = origin.offset(3, 3, 7);
        var item = new ItemEntity(level, flatPos.getX() + 0.5, flatPos.getY(), flatPos.getZ() + 0.5, new ItemStack(Items.EMERALD, 2));
        item.setNoPickUpDelay();
        item.setOnGround(true);
        level.addFreshEntity(item);
        try {
            var route = new GolemTaskRoute(worker);
            test.assertTrue(route.planItems(List.of(item)), "Route plans flat item + return leg");
            worker.moveTo(flatPos.getX() + 0.5, flatPos.getY(), flatPos.getZ() + 0.5, 0, 0);
            worker.setOnGround(true);
            worker.carried(new ItemStack(Items.EMERALD, 2));
            // Seal the worker inside a 2-high stone enclosure around flatPos so no detour back to home exists.
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    level.setBlock(flatPos.offset(dx, 0, dz), Blocks.STONE.defaultBlockState(), 2);
                    level.setBlock(flatPos.offset(dx, 1, dz), Blocks.STONE.defaultBlockState(), 2);
                }
            }
            route.beginReturn();
            test.assertTrue(route.returning(), "Route must enter returning state when away from home");
            for (int tick = 0; tick < GolemHomeReturn.GROUNDED_UNREACHABLE_TICKS + 2; tick++) {
                route.tickReturn();
            }
            test.assertTrue(worker.blockPosition().equals(home),
                    "Walled-off returning golem must teleport back to home; actual=" + worker.blockPosition());
            test.assertTrue(worker.carried().getCount() == 2, "Teleporting home must preserve carried cargo");
            test.assertTrue(route.empty(), "Route must clear after teleporting home");
        } finally {
            item.discard();
            worker.discard();
        }

        // Case C: Teleport to home on top of a Chest lands flush on top of the Chest.
        var chestPos = origin.offset(2, 3, 4);
        level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 2);
        var chestHome = chestPos.above();
        var chestGolem = spawnGolem(level, chestHome, Direction.UP, GolemCoreType.FILL);
        chestGolem.moveTo(pitPos.getX() + 0.5, pitPos.getY(), pitPos.getZ() + 0.5, 0, 0);
        try {
            test.assertTrue(GolemHomeReturn.teleportHome(chestGolem), "Teleport onto chest home must succeed");
            test.assertTrue(Math.abs(chestGolem.getX() - (chestHome.getX() + 0.5)) < 0.01
                    && Math.abs(chestGolem.getZ() - (chestHome.getZ() + 0.5)) < 0.01
                    && chestGolem.getY() >= chestPos.getY() + 0.85 && chestGolem.getY() <= chestHome.getY() + 0.05,
                    "Teleport onto chest home must land flush on top of chest, actual=" + chestGolem.position());
        } finally {
            chestGolem.discard();
        }
        test.succeed();
    }
}

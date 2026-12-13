package me.zer0m1nd.thaumacont.base.compat.kubejs;

import dev.latvian.mods.kubejs.event.EventGroup;
import dev.latvian.mods.kubejs.event.EventGroupWrapper;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.event.Extra;
import dev.latvian.mods.kubejs.script.BindingsEvent;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.kubejs.script.data.DataPackEventJS;
import java.util.List;
import java.util.Locale;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import me.zer0m1nd.thaumacont.base.api.crafting.InfusionLifecycle;
import me.zer0m1nd.thaumacont.base.api.research.AspectDiscoveredEvent;
import me.zer0m1nd.thaumacont.base.api.research.ResearchCompletedEvent;
import me.zer0m1nd.thaumacont.base.api.research.ScanEvent;
import me.zer0m1nd.thaumacont.base.api.research.WarpChangeEvent;
import me.zer0m1nd.thaumacont.base.api.research.WarpEncounterEvent;

/** KubeJS owns this entry point. Forge and the core registries do not reference this package. */
public final class RuntimeScripts {
    private static EventHandler aspectTypes, wandParts, upgrades, golems, scanned, research, discovered, warp, encounter, infusion, warpDefinitions;
    private static List<Runnable> pending = List.of();
    private RuntimeScripts() {}

    public static void register(EventGroup group) {
        aspectTypes = group.startup("aspectTypes", () -> StartupScriptEvents.AspectTypes.class);
        wandParts = group.startup("wandParts", () -> StartupScriptEvents.WandPartsEvent.class);
        upgrades = group.startup("focusUpgrades", () -> StartupScriptEvents.FocusUpgrades.class);
        golems = group.startup("golems", () -> StartupScriptEvents.Golems.class);
        scanned = group.server("scanned", () -> Scanned.class);
        research = group.server("researchCompleted", () -> Research.class).extra(Extra.STRING);
        discovered = group.server("aspectDiscovered", () -> Discovered.class);
        warp = group.server("warpChanged", () -> Warp.class).hasResult();
        encounter = group.server("warpEvent", () -> Encounter.class).hasResult();
        infusion = group.server("infusionCompleted", () -> Infusion.class);
        warpDefinitions = group.server("warpEvents", () -> WarpScriptData.class);

        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(RuntimeScripts::installCallbacks);
        bus.addListener((ScanEvent event) -> {
            if (scanned.hasListeners()) scanned.post(ScriptType.SERVER, new Scanned(event));
        });
        bus.addListener((ResearchCompletedEvent event) -> {
            if (research.hasListeners()) research.post(ScriptType.SERVER, event.getResearchKey(), new Research(event));
        });
        bus.addListener((AspectDiscoveredEvent event) -> {
            if (discovered.hasListeners()) discovered.post(ScriptType.SERVER, new Discovered(event));
        });
        bus.addListener((WarpChangeEvent event) -> {
            if (warp.hasListeners() && warp.post(ScriptType.SERVER, new Warp(event)).interruptFalse()) event.setCanceled(true);
        });
        bus.addListener((WarpEncounterEvent event) -> {
            if (encounter.hasListeners() && encounter.post(ScriptType.SERVER, new Encounter(event)).interruptFalse()) event.setCanceled(true);
        });
        InfusionLifecycle.observeCompleted("thaumacontinuum:kubejs", 0, context -> {
            if (infusion.hasListeners() && context.matrix().getLevel() instanceof net.minecraft.server.level.ServerLevel)
                infusion.post(ScriptType.SERVER, new Infusion(context));
        });
    }

    public static void bind(BindingsEvent event) {
        var api = new ThaumaContinuumJS(event.getType());
        event.add("ThaumaContinuum", api);
        event.add("Thaumcraft", api);
        // Pack scripts written before the rename must subscribe to the same handlers.
        event.add("ThaumcraftEvents", new EventGroupWrapper(event.getType(), ThaumaContinuumEvents.GROUP));
    }

    /** This hook runs immediately after KubeJS has evaluated all startup_scripts. */
    public static void initStartup() {
        var types = new StartupScriptEvents.AspectTypes();
        var parts = new StartupScriptEvents.WandPartsEvent();
        var foci = new StartupScriptEvents.FocusUpgrades();
        if (aspectTypes.hasListeners()) aspectTypes.post(ScriptType.STARTUP, types);
        if (wandParts.hasListeners()) wandParts.post(ScriptType.STARTUP, parts);
        if (upgrades.hasListeners()) upgrades.post(ScriptType.STARTUP, foci);
        if (golems.hasListeners()) {
            var event = new StartupScriptEvents.Golems();
            golems.post(ScriptType.STARTUP, event);
            event.publish();
        }
        pending = StartupScriptEvents.publish(types, parts, foci);
    }
    private static void installCallbacks(ServerAboutToStartEvent event) {
        // Server worlds may restart in the same JVM. Rod and focus registries live for the JVM.
        var install = pending;
        pending = List.of();
        install.forEach(Runnable::run);
    }
    public static void generate(DataPackEventJS pack) {
        var data = new WarpScriptData();
        if (warpDefinitions.hasListeners()) warpDefinitions.post(ScriptType.SERVER, data);
        data.publish(pack);
    }

    public static final class Scanned extends EventJS {
        public final ServerPlayer player;
        public final me.zer0m1nd.thaumacont.base.research.ScanTarget target;
        public final me.zer0m1nd.thaumacont.base.research.ScanRules.Result result;
        Scanned(ScanEvent event) { player = event.getPlayer(); target = event.getTarget(); result = event.getScanResult(); }
    }
    public static final class Research extends EventJS {
        public final ServerPlayer player;
        public final String key;
        Research(ResearchCompletedEvent event) { player = event.getPlayer(); key = event.getResearchKey(); }
    }
    public static final class Discovered extends EventJS {
        public final ServerPlayer player;
        public final me.zer0m1nd.thaumacont.base.api.aspects.Aspect aspect;
        Discovered(AspectDiscoveredEvent event) { player = event.getPlayer(); aspect = event.getAspect(); }
    }
    public static final class Warp extends EventJS {
        private final WarpChangeEvent event;
        public final ServerPlayer player;
        public final String kind;
        public final int before;
        Warp(WarpChangeEvent event) {
            this.event = event; player = event.getPlayer(); kind = event.getKind().name().toLowerCase(Locale.ROOT); before = event.getBefore();
        }
        public int getDelta() { return event.getDelta(); }
        public void setDelta(int delta) { event.setDelta(delta); }
        public int getAfter() { return event.getAfter(); }
    }
    public static final class Encounter extends EventJS {
        private final WarpEncounterEvent event;
        public final ServerPlayer player;
        public final int strength;
        Encounter(WarpEncounterEvent event) { this.event = event; player = event.getPlayer(); strength = event.getStrength(); }
        public String getId() { return event.getEventId().toString(); }
        public void setId(String replacement) { event.setEventId(ResourceLocation.parse(replacement)); }
    }
    public static final class Infusion extends EventJS {
        public final InfusionLifecycle.Context context;
        Infusion(InfusionLifecycle.Context context) { this.context = context; }
        public net.minecraft.world.item.ItemStack getResult() { return context.result(); }
        public me.zer0m1nd.thaumacont.base.content.InfusionMatrixBlockEntity getMatrix() { return context.matrix(); }
        public String getPlayerName() { return context.playerName(); }
        public ServerPlayer getPlayer() {
            var level = (net.minecraft.server.level.ServerLevel) context.matrix().getLevel();
            return level.getServer().getPlayerList().getPlayerByName(context.playerName());
        }
    }
}

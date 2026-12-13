package me.zer0m1nd.thaumacont.base.resources;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

/** A repository source is queried again on Retry. Missing originals never block vanilla GUI startup. */
@Mod.EventBusSubscriber(modid="thaumacontinuum",bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public class ExternalResourceLoading {
    private static final org.slf4j.Logger LOGGER=com.mojang.logging.LogUtils.getLogger();
    public static final String PACK_ID="thaumacontinuum_original_resources";
    @SubscribeEvent public static void addPacks(AddPackFindersEvent event) {
        if(event.getPackType()==PackType.CLIENT_RESOURCES)
            event.addRepositorySource(consumer->discover(FMLPaths.GAMEDIR.get().toAbsolutePath().normalize(),consumer));
    }
    private static void discover(Path game,Consumer<Pack> consumer) {
        LegacyLocalizationLoading.discover(game,consumer);
        var logos = new HashMap<String,OriginalResources.Snapshot>();
        try {
            var mapping=OriginalResources.mappings();
            var requirements = AddonResourceRequirements.installed();
            var hashes = new HashSet<>(OriginalDownloadTargets.base(mapping).sources().hashes().values());
            for (var req : requirements) if ("Thaumcraft".equals(req.legacyModId()) && "1.7.10".equals(req.minecraftVersion())) {
                hashes.add(req.sha256());
                hashes.addAll(req.sources().hashes().values());
            }
            var scan=OriginalResourceSelection.scan(game,mapping,hashes);
            var source=scan.automatic();
            if(source==null)ResourceLoadingState.failure("Thaumcraft 4.2.3.5: required resources are missing or damaged.\nhttps://www.curseforge.com/minecraft/mc-mods/thaumcraft/files/2227552");
            else {
                var woodTextures = new HashMap<String, byte[]>();
                var vanilla = net.minecraft.client.Minecraft.getInstance().getVanillaPackResources();
                var storage = net.minecraftforge.fml.ModList.get().getModFileById("functionalstorage");
                MagicalWoodTextures.generate(source.resources(), (namespace, path) -> {
                    if (namespace.equals("minecraft")) {
                        var supplier = vanilla.getResource(PackType.CLIENT_RESOURCES,
                                net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/" + path));
                        return supplier == null ? null : supplier.get();
                    }
                    var file = storage.getFile().findResource("assets", namespace, "textures", path);
                    return java.nio.file.Files.isRegularFile(file) ? java.nio.file.Files.newInputStream(file) : null;
                }, storage != null && storage.getMods().stream().anyMatch(mod -> mod.getModId().equals("functionalstorage")
                        && me.zer0m1nd.thaumacont.base.compat.functionalstorage.DrawerWoodSupport.supports(mod.getVersion().toString())), woodTextures);
                var output=ExternalResourceCache.convert(source,mapping);
                output.putAll(woodTextures);
                add(consumer,PACK_ID,"Thaumcraft 4 original resources",output);
                LOGGER.info("Loaded original TC4 assets from {} (SHA-256 {})",source.file(),source.sha256());
            }
            var primary = new HashMap<String,AddonResourceRequirements.Requirement>();
            var logoOwners = LegacyModLogo.primarySourceOwners();
            for (var requirement : requirements) {
                if (logoOwners.contains(requirement.owner())) primary.putIfAbsent(requirement.owner(), requirement);
            }
            // A participating addon can reserve its modern logoFile even when its old mod has no image.
            primary.keySet().forEach(owner -> logos.put(owner, null));
            var addons=AddonResourceRequirements.scan(game,requirements);
            addons.missing().forEach(ResourceLoadingState::failure);
            addons.warnings().forEach(ResourceLoadingState::warning);
            for(var resolved:addons.resolved()) {
                var owner = resolved.requirement().owner();
                if (primary.get(owner) == resolved.requirement())
                    logos.put(owner, resolved.source());
                try {
                    var output=AddonResourceRequirements.convert(resolved,resources->{
                        me.zer0m1nd.thaumacont.base.api.resources.ExternalResourceConverters.prepare(resolved.requirement().owner(),resources);
                        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new me.zer0m1nd.thaumacont.base.api.resources.PrepareExternalResourcesEvent(resolved.requirement().owner(),resources));
                    });
                    add(consumer,PACK_ID+"/"+owner+"/"+AddonResourceRequirements.packName(resolved),owner+" original resources",output);
                }catch(IOException|RuntimeException failure){ResourceLoadingState.failure(resolved.requirement().name()+": "+failure.getMessage());LOGGER.warn("Cannot prepare addon resources",failure);}
            }
        }catch(IOException|RuntimeException failure){ResourceLoadingState.failure(String.valueOf(failure.getMessage()));LOGGER.warn("Cannot prepare original resource packs",failure);}
        ForgeModLogos.update(logos);
    }
    private static void add(Consumer<Pack> consumer,String id,String name,Map<String,byte[]> output) throws IOException {
        var resources = new OriginalResourcePack(id,output);
        Pack.ResourcesSupplier supplier=key->resources;
        var metadata=Pack.readPackInfo(id,supplier);if(metadata==null)throw new IOException("Cannot read resource pack: "+name);
        consumer.accept(Pack.create(id,Component.literal(name),true,supplier,metadata,PackType.CLIENT_RESOURCES,Pack.Position.BOTTOM,true,PackSource.BUILT_IN));
    }
    private ExternalResourceLoading() {}
}

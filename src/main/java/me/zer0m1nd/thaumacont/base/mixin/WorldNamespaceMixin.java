package me.zer0m1nd.thaumacont.base.mixin;

import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelResource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import me.zer0m1nd.thaumacont.base.migration.WorldNamespaceMigration;

@Mixin(value = LevelStorageSource.LevelStorageAccess.class, remap = false)
public abstract class WorldNamespaceMixin {
    @Inject(method={"getDataConfiguration","m_247706_","getDataTag","m_246049_"}, at=@At("HEAD"), remap=false)
    private void continuum$beforeWorldDecode(CallbackInfoReturnable<?> ci) {
        WorldNamespaceMigration.open(((LevelStorageSource.LevelStorageAccess)(Object)this).getLevelPath(LevelResource.ROOT));
    }
    @Inject(method="readAdditionalLevelSaveData", at=@At("HEAD"), remap=false)
    private void continuum$beforeForgeSnapshot(CallbackInfo ci) {
        WorldNamespaceMigration.open(((LevelStorageSource.LevelStorageAccess)(Object)this).getLevelPath(LevelResource.ROOT));
    }
}

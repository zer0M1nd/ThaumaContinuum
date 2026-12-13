package me.zer0m1nd.thaumacont.base.api.kubejs;

import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;

/** A virtual data pack destination supplied by the active script integration. */
@FunctionalInterface
public interface KubeJSDataSink {
    void write(ResourceLocation path, JsonElement json);
}

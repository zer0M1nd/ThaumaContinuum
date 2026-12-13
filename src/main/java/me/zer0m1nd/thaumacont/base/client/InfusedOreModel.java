package me.zer0m1nd.thaumacont.base.client;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.IQuadTransformer;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import me.zer0m1nd.thaumacont.base.config.TCConfig;
import me.zer0m1nd.thaumacont.base.content.ShardType;

/** TC4 applied minimum block light only to the second, tinted pass of the ore. */
@Mod.EventBusSubscriber(modid="thaumacontinuum", value=Dist.CLIENT)
public final class InfusedOreModel extends BakedModelWrapper<BakedModel> {
    private final ConcurrentHashMap<BakedQuad, BakedQuad[]> litVeins = new ConcurrentHashMap<>();
    private static int previousPercent = -1;

    InfusedOreModel(BakedModel model) { super(model); }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType layer) {
        var quads = originalModel.getQuads(state, side, random, data, layer);
        int light = TCConfig.CLIENT.infusedStoneGlowPercent.get() * 15 / 100;
        if (light == 0 || quads.isEmpty()) return quads;
        return quads.stream().map(q -> q.getTintIndex() == 0 ? vein(q, light) : q).toList();
    }

    private BakedQuad vein(BakedQuad source, int light) {
        var levels = litVeins.computeIfAbsent(source, q -> new BakedQuad[16]);
        synchronized (levels) {
            if (levels[light] == null) {
                int[] vertices = source.getVertices().clone();
                for (int offset=IQuadTransformer.UV2; offset<vertices.length; offset+=IQuadTransformer.STRIDE) {
                    int packed=vertices[offset];
                    vertices[offset]=(packed & 0xffff0000) | Math.max(packed & 0xffff, light << 4);
                }
                levels[light] = new BakedQuad(vertices, source.getTintIndex(), source.getDirection(), source.getSprite(), false, false);
            }
            return levels[light];
        }
    }

    static int color(ShardType shard) {
        if (shard != ShardType.ENTROPY) return shard.tint();
        int percent = TCConfig.CLIENT.infusedStoneGlowPercent.get();
        return 0xff000000 | ((0x55 + 64 * percent / 100) << 16) | (0x55 << 8) | (0x77 + 98 * percent / 100);
    }

    @SubscribeEvent public static void refresh(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || Minecraft.getInstance().level == null) return;
        int percent = TCConfig.CLIENT.infusedStoneGlowPercent.get();
        if (previousPercent != -1 && previousPercent != percent) Minecraft.getInstance().levelRenderer.allChanged();
        previousPercent = percent;
    }
}

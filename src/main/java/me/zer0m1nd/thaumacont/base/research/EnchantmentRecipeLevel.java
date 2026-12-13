package me.zer0m1nd.thaumacont.base.research;

import net.minecraft.resources.ResourceLocation;

public record EnchantmentRecipeLevel(ResourceLocation recipe,int before,int after) {
    public static EnchantmentRecipeLevel parse(ResourceLocation row) {
        String path=row.getPath();
        int split=path.lastIndexOf("/levels/"), slash=path.lastIndexOf('/');
        if(split<=0 || slash<=split+8)return null;
        try {
            int before=Integer.parseInt(path.substring(split+8,slash));
            int after=Integer.parseInt(path.substring(slash+1));
            return before>=0 && after>before && after<=256
                    ? new EnchantmentRecipeLevel(row.withPath(path.substring(0,split)),before,after) : null;
        } catch(NumberFormatException invalid) { return null; }
    }
}

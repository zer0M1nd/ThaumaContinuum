package me.zer0m1nd.thaumacont.base.api.aspects;
import me.zer0m1nd.thaumacont.base.aspect.Aspect;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;

/** Optional extraction attachments can use a smelter without sharing its fuel or input inventory. */
public interface EssentiaSmelter {
    AspectAmounts smeltedAspects();
    int extractSmelted(Aspect aspect,int amount,boolean simulate);
    default int alembicLimit(){return 5;}
    default int exportInterval(){return 40;}
}

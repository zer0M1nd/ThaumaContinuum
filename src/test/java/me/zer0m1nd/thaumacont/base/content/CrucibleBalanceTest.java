package me.zer0m1nd.thaumacont.base.content;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import me.zer0m1nd.thaumacont.base.aspect.*;
import static org.junit.jupiter.api.Assertions.*;

class CrucibleBalanceTest {
    final AspectCatalog catalog=new AspectCatalog(Arrays.stream(LegacyAspect.values()).map(LegacyAspect::create).toList());
    @Test void balancesEveryNetUnitBeforeRoundingAndLeavesTheRecipeAlone(){
        var fire=catalog.require("ignis");var order=catalog.require("ordo");var earth=catalog.require("terra");
        var fees=new AspectAmounts().add(fire,2).add(order,9);var unit=new AspectAmounts().add(fire,3).add(earth,1);
        var result=CrucibleBalance.costs(fees,unit,2,true,1.25);
        assertEquals(8,result.amount(fire));assertEquals(12,result.amount(order));assertEquals(3,result.amount(earth));
        assertEquals(2,fees.amount(fire));assertFalse(fees.contains(earth));
        assertEquals(3,CrucibleBalance.costs(fees,unit,2,false,1.25).amount(fire));
        assertFalse(CrucibleBalance.costs(fees,unit,2,false,1.25).contains(earth));
        assertEquals(0,CrucibleBalance.costs(fees,unit,2,true,0).total());
    }
    @Test void explicitOneAndAutomaticOneAreDifferent(){
        assertEquals(1,CrucibleBalance.multiplier("default",false));assertEquals(2,CrucibleBalance.multiplier("default",true));
        for(var value:java.util.List.of("1",1,1.0)){assertTrue(CrucibleBalance.validMultiplier(value));assertEquals(1,CrucibleBalance.multiplier(value,true));}
        for(var value:java.util.List.of("","nan",Double.POSITIVE_INFINITY,-1,true))assertFalse(CrucibleBalance.validMultiplier(value));
    }
}

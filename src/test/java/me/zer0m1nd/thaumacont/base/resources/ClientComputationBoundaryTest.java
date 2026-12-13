package me.zer0m1nd.thaumacont.base.resources;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;
import static org.junit.jupiter.api.Assertions.*;

class ClientComputationBoundaryTest {
    @Test void localWandCatalogUsesItsOwnMappings()throws Exception{
        try(var input=getClass().getResourceAsStream("/me/zer0m1nd/thaumacont/base/research/BrowserRecipes.class")){
            var type=new ClassNode();new ClassReader(input).accept(type,0);
            for(var method:type.methods)if(method.name.equals("legacy")||method.name.equals("arcane"))
                for(var instruction:method.instructions)if(instruction instanceof MethodInsnNode call)
                    assertNotEquals("me/zer0m1nd/thaumacont/base/aspect/item/LegacyItemMappings",call.owner,"Client catalog cannot read server reload globals");
        }
    }
    @Test void clientDoesNotRequestTablesOrCatalogsAndServerDoesNotRebroadcastVanillaInputs()throws Exception{
        for(String name:new String[]{"client/ClientItemAspects","compat/jei/ThaumaContinuumJei","aspect/sync/ServerAspectData"}){
            try(var input=getClass().getResourceAsStream("/me/zer0m1nd/thaumacont/base/"+name+".class")){
                assertNotNull(input);var type=new ClassNode();new ClassReader(input).accept(type,0);
                for(var method:type.methods)for(var instruction:method.instructions){
                    if(instruction instanceof TypeInsnNode allocation){
                        assertNotEquals("me/zer0m1nd/thaumacont/base/network/AspectDataRequest",allocation.desc);
                        assertNotEquals("me/zer0m1nd/thaumacont/base/network/BrowserRecipesRequest",allocation.desc);
                        assertNotEquals("net/minecraft/network/protocol/game/ClientboundUpdateRecipesPacket",allocation.desc);
                        assertNotEquals("net/minecraft/network/protocol/game/ClientboundUpdateTagsPacket",allocation.desc);
                    }
                    if(instruction instanceof MethodInsnNode call&&name.equals("client/ClientItemAspects")){
                        assertNotEquals("me/zer0m1nd/thaumacont/base/compat/jei/JeiInferenceExport",call.owner,"Authoritative inference cannot mix live client recipes or candidates");
                        assertFalse(call.owner.equals("me/zer0m1nd/thaumacont/base/aspect/sync/AspectDataSet")&&(call.name.equals("merge")||call.name.equals("missing")));
                    }
                }
            }
        }
    }
}

package me.zer0m1nd.thaumacont.base.migration;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SavedCommandsTest {
    private static void check(String old, String expected) {
        CompoundTag tag=new CompoundTag();tag.putString("Command",old);
        var changed=(CompoundTag)SavedIdentifiers.nbt(tag,"");
        assertEquals(expected,changed.getString("Command"));
        assertEquals(expected,((CompoundTag)SavedIdentifiers.nbt(changed,"")).getString("Command"));
    }

    @Test void tellrawTextAndHoverItemHaveDifferentMeanings() {
        check("execute as @a run tellraw @s {\"text\":\"thaumcraft:wand\",\"hoverEvent\":{\"action\":\"show_item\",\"contents\":{\"id\":\"thaumcraft:wand\"}}}",
              "execute as @a run tellraw @s {\"text\":\"thaumcraft:wand\",\"hoverEvent\":{\"action\":\"show_item\",\"contents\":{\"id\":\"thaumacontinuum:wand\"}}}");
        check("tellraw @a {\"translate\":\"block.thaumcraft.table\",\"extra\":[\"thaumcraft:table\"]}",
              "tellraw @a {\"translate\":\"block.thaumacontinuum.table\",\"extra\":[\"thaumcraft:table\"]}");
    }

    @Test void freeFormChatKeepsTheExactMessage() {
        check("/minecraft:say thaumcraft:wand is the old spelling", "/minecraft:say thaumcraft:wand is the old spelling");
        check("execute as @e[type=thaumcraft:wisp] run execute at @s run msg @a  thaumcraft:wisp",
              "execute as @e[type=thaumacontinuum:wisp] run execute at @s run msg @a  thaumcraft:wisp");
        check("tellraw @a \"thaumcraft:wisp\"", "tellraw @a \"thaumcraft:wisp\"");
    }

    @Test void nbtPredicatesStillFollowPhysicalIds() {
        check("execute if data block ~ ~ ~ Items[{id:\"thaumcraft:wand\"}] run say thaumcraft:wand",
              "execute if data block ~ ~ ~ Items[{id:\"thaumacontinuum:wand\"}] run say thaumcraft:wand");
        check("data merge storage thaumcraft:state {id:'thaumcraft:wand',CustomName:'{\"text\":\"thaumcraft:wand\"}',note:'https://example.org/'}",
              "data merge storage thaumacontinuum:state {id:'thaumacontinuum:wand',CustomName:'{\"text\":\"thaumcraft:wand\"}',note:'https://example.org/'}");
    }
}

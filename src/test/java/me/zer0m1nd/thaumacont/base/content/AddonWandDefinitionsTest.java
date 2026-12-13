package me.zer0m1nd.thaumacont.base.content;

import com.google.gson.*;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import me.zer0m1nd.thaumacont.base.aspect.*;
import me.zer0m1nd.thaumacont.base.migration.SeriesNamespaces;
import static org.junit.jupiter.api.Assertions.*;

class AddonWandDefinitionsTest {
    @Test void addonRodAndCapHaveIndependentJsonProperties() {
        var rod=WandParts.Rod.decode(JsonParser.parseString("""
            {"tag":"example:oak","capacity":120,"craftCost":5,"staff":true,"glowing":true,"regenerates":"aer","texture":"example:rod.png"}
            """).getAsJsonObject());
        assertTrue(rod.staff());assertTrue(rod.glowing());assertFalse(rod.runes());assertEquals(120,rod.capacity);
        var json=JsonParser.parseString("""
            {"tag":"example:cap","cost":0.8,"aspectCosts":{"aer":0.6},"texture":"example:cap.png"}
            """).getAsJsonObject();
        var cap=WandParts.Cap.decode(json);assertEquals(.6f,cap.cost("aer"));assertEquals(.8f,cap.cost("terra"));
        json.addProperty("cost",-1);assertThrows(IllegalArgumentException.class,()->WandParts.Cap.decode(json));
    }
    @Test void savedUpgradeKeyWinsOverObsoleteNumericAlias() {
        var tag=new CompoundTag();tag.putString("key","thaumacontinuum:dowsing");tag.putShort("id",(short)0);
        assertEquals(FocusUpgrade.DOWSING.id,FocusUpgrade.savedId(tag));
        tag.putString("key", SeriesNamespaces.former("thaumacontinuum") + ":dowsing");
        assertEquals(FocusUpgrade.DOWSING.id, FocusUpgrade.savedId(tag));
        tag.putString("key","missing:upgrade");assertEquals(-1,FocusUpgrade.savedId(tag));
        tag.remove("key");assertEquals(FocusUpgrade.POTENCY.id,FocusUpgrade.savedId(tag));
    }
    @Test void restoredComponentUsesItsRegisteredDefinition() {
        String old = SeriesNamespaces.former("thaumacont_forbidden") + ":profane";
        var parts = java.util.Map.of("thaumacont_forbidden:profane", 50, "example:profane", 75);
        assertEquals(50, SeriesNamespaces.savedEntry(parts, old, 25));
        assertEquals(75, SeriesNamespaces.savedEntry(parts, "example:profane", 25));
        assertEquals(25, SeriesNamespaces.savedEntry(parts, "missing:profane", 25));
        assertEquals(90, SeriesNamespaces.savedEntry(java.util.Map.of(old, 90), old, 25));
    }
    @Test void namespacedAspectsParticipateInTheGraphAndCyclesAreRejected() {
        var rows=new JsonArray();for(var value:me.zer0m1nd.thaumacont.base.data.AddonDefinitions.bundled("/data/thaumacontinuum/aspect_registry.json"))rows.add(value);
        rows.add(JsonParser.parseString("""
            {"tag":"example:insight","color":123456,"components":["aer","cognitio"],"chatColor":"f","blendFactor":1}
            """));
        var catalog=AspectDefinitions.decode(rows);
        assertEquals("example:insight",catalog.combine(catalog.require("aer"),catalog.require("cognitio")).orElseThrow().tag());
        rows.get(rows.size()-1).getAsJsonObject().getAsJsonArray("components").set(0,new JsonPrimitive("example:insight"));
        assertThrows(IllegalArgumentException.class,()->AspectDefinitions.decode(rows));
    }
}

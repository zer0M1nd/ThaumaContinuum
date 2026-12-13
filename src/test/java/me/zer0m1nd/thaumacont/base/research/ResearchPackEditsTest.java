package me.zer0m1nd.thaumacont.base.research;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ResearchPackEditsTest {
    @Test void addingToExistingCategoryUsesOriginalArtworkAndHidingPreservesKnowledgeKey(){
        var doc=JsonParser.parseString("{categories:[{key:'PACK',extend:true,research:[{key:'SECOND',parents:['FIRST']}]},{key:'PACK',icon:'minecraft:book',background:'pack:bg',research:[{key:'FIRST'}]}]}").getAsJsonObject();
        var patches=JsonParser.parseString("[{research:'SECOND',set:{warp:2},addParents:['FIRST','THIRD']},{research:'FIRST',hide:true}]").getAsJsonArray();
        ResearchPackEdits.apply(doc,patches);
        var category=doc.getAsJsonArray("categories").get(0).getAsJsonObject();
        assertEquals("minecraft:book",category.get("icon").getAsString());
        var second=category.getAsJsonArray("research").get(0).getAsJsonObject();
        assertEquals(2,second.get("warp").getAsInt());
        assertEquals(JsonParser.parseString("['FIRST','THIRD']"),second.get("parents"));
        assertEquals(JsonParser.parseString("['FIRST']"),doc.get("packHiddenResearch"));
        assertEquals("FIRST",doc.getAsJsonArray("categories").get(1).getAsJsonObject().getAsJsonArray("research").get(0).getAsJsonObject().get("key").getAsString());
        assertThrows(IllegalArgumentException.class,()->ResearchPackEdits.apply(doc,JsonParser.parseString("[{research:'ABSENT',hide:true}]").getAsJsonArray()));
    }
}

package me.zer0m1nd.thaumacont.base.content;

import java.util.BitSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StorageChestLayoutTest {
    @Test void everySlotCanBeReachedAtEverySize() {
        for(int n:new int[]{54,81,108,162}) for(int w:new int[]{320,428,640,960}) for(int h:new int[]{180,240,320,540}){
            var l=StorageChestLayout.fit(n,w,h); var seen=new BitSet();
            assertTrue(l.width()<=w && l.height()<=h);
            assertEquals(0,l.clamp(-2));assertEquals(l.lastRow(),l.clamp(999));
            for(int top=0;top<=l.lastRow();top++)for(int slot=0;slot<n;slot++)if(l.visible(slot,top)){
                assertTrue(slot/l.columns()-top>=0 && slot/l.columns()-top<l.rows());seen.set(slot);
            }
            assertEquals(n,seen.cardinality());
        }
        assertEquals(0,StorageChestLayout.fit(162,680,360).lastRow());
        assertTrue(StorageChestLayout.fit(162,320,240).lastRow()>0);
    }
}

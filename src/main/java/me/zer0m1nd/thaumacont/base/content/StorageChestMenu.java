package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;

/** Vanilla transfer order and network IDs remain fixed for every chest size. */
public class StorageChestMenu extends ChestMenu {
    public StorageChestMenu(int id, Inventory inventory, Container chest) {
        super(TCArcane.storageChestMenu(chest.getContainerSize()),id,inventory,chest,chest.getContainerSize()/9);
    }

    /** Vanilla slots have immutable coordinates. The client replaces their view over the same container. */
    public void arrange(StorageChestLayout layout,int first) {
        int size=layout.size();
        for(int i=0;i<slots.size();i++){
            Slot old=slots.get(i);
            int local=old.getContainerSlot(),x,y;
            boolean active=i>=size || layout.visible(i,first);
            if(i<size){
                x=8+18*(i%layout.columns());
                y=18+18*(i/layout.columns()-first);
            }else{
                x=layout.playerX()+18*(local%9);
                y=layout.height()-(local<9?24:82-18*((local-9)/9));
            }
            Slot view=new Slot(old.container,local,x,y) {
                @Override public boolean isActive(){return active;}
            };
            view.index=old.index;
            slots.set(i,view);
        }
    }
}

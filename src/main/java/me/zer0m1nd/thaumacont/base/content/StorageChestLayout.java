package me.zer0m1nd.thaumacont.base.content;

/** Slot coordinates use the GUI's scaled pixels; world storage and slot IDs never change. */
public record StorageChestLayout(int size,int columns,int rows) {
    public static StorageChestLayout fit(int size,int width,int height) {
        int availableRows=Math.max(1,(height-120)/18);
        int availableColumns=Math.max(9,Math.min(27,(width-26)/18));
        int desiredColumns=9*((size+9*availableRows-1)/(9*availableRows));
        int columns=Math.min(availableColumns,Math.max(9,desiredColumns));
        return new StorageChestLayout(size,columns,Math.min(availableRows,(size+columns-1)/columns));
    }
    public int lastRow(){return (size+columns-1)/columns-rows;}
    public int width(){return 14+columns*18+(lastRow()>0?10:0);}
    public int height(){return 114+18*rows;}
    public int clamp(int row){return Math.max(0,Math.min(lastRow(),row));}
    public boolean visible(int slot,int first){return slot>=first*columns&&slot<Math.min(size,(first+rows)*columns);}
    public int playerX(){return (width()-162)/2+1;}
}

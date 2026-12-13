package me.zer0m1nd.thaumacont.base.aspect.editor;

import com.google.gson.*;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** Player labels describe history entries. Only the server chooses world-relative paths. */
public class EditorPackStore {
    public record Saved(Path directory,String packId,long order,String displayName) {}
    public static String safeName(String name){
        name=name.strip();
        if(name.isEmpty()||name.length()>64||!name.matches("[\\p{L}\\p{N}_ -]+"))throw new IllegalArgumentException("修改说明限文字、数字、空格、下划线和连字符（最多 64 字）");
        return name;
    }
    public static String nextName(Path root,String player)throws IOException{
        return safeName(player.replaceAll("[^\\p{L}\\p{N}_-]","_"));
    }
    public static Saved write(Path root,String name,String player,EditorDefinitions edits,long loadedOrder)throws IOException{
        var rows=new JsonArray();
        edits.entries().forEach((target,amounts)->rows.add(EditorWorldPack.set(target,null,amounts)));
        return write(root,name,player,rows);
    }
    public static Saved write(Path root,String name,String player,JsonArray rows)throws IOException{
        String label=safeName(name.isBlank()?nextName(root,player):name);
        return EditorWorldPack.change(root,label,table->{
            for(var value:rows){var row=value.getAsJsonObject();table.put(EditorWorldPack.key(row),row.deepCopy());}
        },false);
    }
}

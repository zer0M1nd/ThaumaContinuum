package me.zer0m1nd.thaumacont.base.aspect.editor;

import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.function.Consumer;

/** One world-owned pack, with reversible directory replacement and a bounded per-target history. */
public final class EditorWorldPack {
    public static final String NAME="tc4_aspect_overrides", PACK_ID="file/"+NAME;
    private static final String HISTORY=".tc4_history.json";
    private static final int KEEP_HISTORY=12;
    private EditorWorldPack() {}
    public static JsonObject set(String target, JsonObject nbt, Map<String,Integer> values) {
        var row=new JsonObject();row.addProperty("target",target);
        if(nbt!=null && nbt.size()>0)row.add("nbt",nbt.deepCopy());
        var amounts=new JsonObject();values.forEach(amounts::addProperty);row.add("set",amounts);return row;
    }
    public static String key(JsonObject row) {
        String target=row.get("target").getAsString();EditorDefinitions.validateKey(target);
        return !row.has("nbt")?target:target+"\n"+new me.zer0m1nd.thaumacont.base.aspect.item.ItemNbtPredicate(row.getAsJsonObject("nbt")).canonical();
    }
    static void validateDraft(JsonObject row){
        AspectOverrides.parse(row,0,0,NAME,"editor",0,me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog(),me.zer0m1nd.thaumacont.base.aspect.item.AspectRegistryTargets::editor);
    }
    private static Path pack(Path root){return root.toAbsolutePath().normalize().resolve(NAME);}
    private static Path backup(Path root){return root.toAbsolutePath().normalize().resolveSibling(".tc4_aspect_editor_previous");}

    public static JsonArray rows(Path root) throws IOException {
        var result=new JsonArray();read(pack(root)).values().forEach(result::add);return result;
    }
    private static LinkedHashMap<String,JsonObject> read(Path pack) throws IOException {
        var values=new LinkedHashMap<String,JsonObject>();Path data=pack.resolve("data");
        if(!Files.isDirectory(data))return values;
        try(var dirs=Files.list(data)){
            for(var dir:dirs.sorted().toList()){
                var path=dir.resolve("aspect_overrides/editor.json");
                if(!Files.isRegularFile(path))continue;
                var json=readObject(path);
                if(json.get("format").getAsInt()!=1)throw new IOException("Unsupported editor format: "+path);
                for(var value:json.getAsJsonArray("entries")){
                    var row=value.getAsJsonObject();
                    if(values.putIfAbsent(key(row),row)!=null)throw new IOException("Duplicate editor entry: "+key(row));
                }
            }
        }
        return values;
    }
    private static JsonObject readObject(Path p)throws IOException {
        try(var reader=Files.newBufferedReader(p)){return JsonParser.parseReader(reader).getAsJsonObject();}
    }
    private static JsonObject journal(Path pack)throws IOException {
        Path file=pack.resolve(HISTORY);if(Files.isRegularFile(file))return readObject(file);
        var result=new JsonObject();result.addProperty("revision",0);result.add("history",new JsonArray());return result;
    }

    public static EditorPackStore.Saved change(Path root,String label,
            Consumer<Map<String,JsonObject>> edit,boolean undo)throws IOException {
        return change(root,label,edit,undo,false);
    }
    static EditorPackStore.Saved migrate(Path root,String label,Map<String,JsonObject> incoming)throws IOException {
        return change(root,label,rows->incoming.forEach(rows::putIfAbsent),false,true);
    }
    private static synchronized EditorPackStore.Saved change(Path root,String label,
            Consumer<Map<String,JsonObject>> edit,boolean undo,boolean allowUnchanged)throws IOException {
        Files.createDirectories(root);
        Path dest=pack(root),previous=backup(root);
        if(Files.isSymbolicLink(dest)||Files.isSymbolicLink(previous))throw new IOException("Editor pack must be a local directory");
        if(!Files.exists(dest)&&Files.exists(previous))move(previous,dest);
        if(Files.exists(previous)){
            if(!Files.isDirectory(previous) || !Files.isRegularFile(previous.resolve("pack.mcmeta"),LinkOption.NOFOLLOW_LINKS)
                    || !Files.isRegularFile(dest.resolve(HISTORY),LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Unrecognized editor backup at "+previous);
            deleteTemporary(previous);
        }
        var before=read(dest);var next=new LinkedHashMap<>(before);var log=journal(dest);var history=log.getAsJsonArray("history");
        if(undo){
            if(history.isEmpty())throw new IOException("No editor change to undo");
            var last=history.remove(history.size()-1).getAsJsonObject();
            last.getAsJsonObject("before").entrySet().forEach(e->{if(e.getValue().isJsonNull())next.remove(e.getKey());else next.put(e.getKey(),e.getValue().getAsJsonObject());});
        }else{
            edit.accept(next);
            if(next.size()>EditorDefinitions.MAX_ENTRIES)throw new IOException("Too many editor entries");
            var changed=new JsonObject();var keys=new LinkedHashSet<>(before.keySet());keys.addAll(next.keySet());
            for(var key:keys)if(!Objects.equals(before.get(key),next.get(key)))changed.add(key,before.containsKey(key)?before.get(key):JsonNull.INSTANCE);
            if(changed.size()==0) {
                if(!allowUnchanged)throw new IOException("No changes");
            } else {
                var batch=new JsonObject();batch.addProperty("label",label);batch.add("before",changed);history.add(batch);
                while(history.size()>KEEP_HISTORY)history.remove(0);
            }
        }
        long revision=Math.addExact(log.get("revision").getAsLong(),1);log.addProperty("revision",revision);
        Path temp=Files.createTempDirectory(root.toAbsolutePath().normalize().getParent(),".tc4_editor_new_");
        try{
            if(Files.isDirectory(dest))copyTree(dest,temp);
            else{
                var meta=new JsonObject();meta.addProperty("pack_format",15);meta.addProperty("description","Thauma Continuum aspect overrides");
                var prefix=new JsonObject();prefix.add("pack",meta);Files.writeString(temp.resolve("pack.mcmeta"),prefix.toString());
            }
            var groups=new TreeMap<String,JsonArray>();var namespaces=new TreeSet<String>();
            before.values().forEach(row->namespaces.add(namespace(row)));
            for(var row:next.values())groups.computeIfAbsent(namespace(row),k->new JsonArray()).add(row);
            namespaces.addAll(groups.keySet());
            for(String ns:namespaces){
                var file=temp.resolve("data").resolve(ns).resolve("aspect_overrides/editor.json");
                var value=new JsonObject();value.addProperty("format",1);value.addProperty("priority",0);
                value.add("entries",groups.getOrDefault(ns,new JsonArray()));Files.createDirectories(file.getParent());Files.writeString(file,value.toString());
            }
            Files.writeString(temp.resolve(HISTORY),log.toString());
            if(Files.exists(dest))move(dest,previous);
            try{move(temp,dest);}catch(IOException failure){if(Files.exists(previous))move(previous,dest);throw failure;}
        }finally{if(Files.exists(temp))deleteTemporary(temp);}
        return new EditorPackStore.Saved(dest,PACK_ID,revision,label);
    }
    public static synchronized void finish(Path root)throws IOException{
        Path previous=backup(root);if(Files.exists(previous))deleteTemporary(previous);
    }
    public static synchronized void rollback(Path root)throws IOException{
        Path dest=pack(root),previous=backup(root);
        if(!Files.isRegularFile(dest.resolve(HISTORY)))throw new IOException("Unrecognized editor transaction");
        Path failed=Files.createTempDirectory(dest.getParent().getParent(),".tc4_editor_failed_");Files.delete(failed);
        move(dest,failed);
        try{if(Files.exists(previous))move(previous,dest);}catch(IOException error){move(failed,dest);throw error;}
        deleteTemporary(failed);
    }
    private static String namespace(JsonObject row) {
        String target=row.get("target").getAsString();EditorDefinitions.validateKey(target);
        String ns=target.split(":",3)[1];
        if(ns.equals(".")||ns.equals(".."))throw new IllegalArgumentException("Invalid namespace "+ns);
        return ns;
    }
    private static void copyTree(Path source,Path target)throws IOException{
        Files.walkFileTree(source,new SimpleFileVisitor<>(){
            public FileVisitResult preVisitDirectory(Path dir,BasicFileAttributes attrs)throws IOException{
                if(attrs.isOther()||Files.isSymbolicLink(dir))throw new IOException("Unsupported editor pack link: "+dir);
                Files.createDirectories(target.resolve(source.relativize(dir)));return FileVisitResult.CONTINUE;
            }
            public FileVisitResult visitFile(Path file,BasicFileAttributes attrs)throws IOException{
                if(!attrs.isRegularFile())throw new IOException("Unsupported editor pack file: "+file);
                Files.copy(file,target.resolve(source.relativize(file)));return FileVisitResult.CONTINUE;
            }
        });
    }
    /** Only the staging/backup paths allocated by this class can reach this operation. */
    private static void deleteTemporary(Path dir)throws IOException{
        String name=dir.getFileName().toString();
        if(!(name.equals(".tc4_aspect_editor_previous")||name.startsWith(".tc4_editor_new_")||name.startsWith(".tc4_editor_failed_")))
            throw new IOException("Not an editor transaction directory");
        Files.walkFileTree(dir,new SimpleFileVisitor<>(){
            public FileVisitResult visitFile(Path file,BasicFileAttributes attrs)throws IOException{Files.delete(file);return FileVisitResult.CONTINUE;}
            public FileVisitResult postVisitDirectory(Path path,IOException error)throws IOException{if(error!=null)throw error;Files.delete(path);return FileVisitResult.CONTINUE;}
        });
    }
    private static void move(Path from,Path to)throws IOException{
        try{Files.move(from,to,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException e){Files.move(from,to);}
    }
}

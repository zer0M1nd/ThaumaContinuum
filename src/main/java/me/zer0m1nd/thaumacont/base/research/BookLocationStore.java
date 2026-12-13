package me.zer0m1nd.thaumacont.base.research;

import com.google.gson.*;
import java.nio.file.*;
import java.io.IOException;
import java.util.Optional;

/** Local navigation preferences, separated by world/server and player. Never stores research permissions. */
public class BookLocationStore {
    private final Path file;
    public BookLocationStore(Path file){this.file=file;}
    private JsonObject read() throws IOException {
        if(!Files.isRegularFile(file))return new JsonObject();
        try {var value=JsonParser.parseString(Files.readString(file));return value.isJsonObject()?value.getAsJsonObject():new JsonObject();}
        catch(JsonParseException invalid){return new JsonObject();}
    }
    public Optional<ResearchBookNavigation.Location> load(String world) throws IOException {
        try {var data=read().getAsJsonObject(world);if(data==null||!data.has("category")||!data.has("x")||!data.has("y"))return Optional.empty();
            double zoom=data.has("zoom")&&data.get("zoom").isJsonPrimitive()?ResearchBookNavigation.snapZoom(data.get("zoom").getAsDouble()):1.0;
            var location=new ResearchBookNavigation.Location(data.get("category").getAsString(),data.get("x").getAsDouble(),data.get("y").getAsDouble(),zoom);
            return Double.isFinite(location.x())&&Double.isFinite(location.y())&&Double.isFinite(location.zoom())&&location.zoom()>0?Optional.of(location):Optional.empty();
        }catch(RuntimeException malformed){return Optional.empty();}
    }
    public boolean hasSeenFirstMeet(String world) throws IOException {
        try {var data=read().getAsJsonObject(world);return data!=null&&data.has("seenFirstMeet")&&data.get("seenFirstMeet").getAsBoolean();}
        catch(RuntimeException malformed){return false;}
    }
    public void markSeenFirstMeet(String world) throws IOException {
        var root=read();
        var data=root.has(world)&&root.get(world).isJsonObject()?root.getAsJsonObject(world):new JsonObject();
        if(data.has("seenFirstMeet")&&data.get("seenFirstMeet").getAsBoolean())return;
        data.addProperty("seenFirstMeet",true);root.add(world,data);
        write(root);
    }
    public void save(String world,ResearchBookNavigation.Location location) throws IOException {
        if(!Double.isFinite(location.x())||!Double.isFinite(location.y())||!Double.isFinite(location.zoom())||location.zoom()<=0)return;
        var root=read();
        var existing=root.has(world)&&root.get(world).isJsonObject()?root.getAsJsonObject(world):null;
        var data=new JsonObject();data.addProperty("category",location.category());data.addProperty("x",location.x());data.addProperty("y",location.y());data.addProperty("zoom",ResearchBookNavigation.snapZoom(location.zoom()));
        if(existing!=null&&existing.has("seenFirstMeet")&&existing.get("seenFirstMeet").isJsonPrimitive())data.add("seenFirstMeet",existing.get("seenFirstMeet"));
        root.add(world,data);
        write(root);
    }
    private void write(JsonObject root) throws IOException {
        Files.createDirectories(file.getParent());var temporary=Files.createTempFile(file.getParent(),"book-location-",".tmp");
        try {Files.writeString(temporary,new GsonBuilder().setPrettyPrinting().create().toJson(root));Files.move(temporary,file,StandardCopyOption.REPLACE_EXISTING);}
        finally {Files.deleteIfExists(temporary);}
    }
}

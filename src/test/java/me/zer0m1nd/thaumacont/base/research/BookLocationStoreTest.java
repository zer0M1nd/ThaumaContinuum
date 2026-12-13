package me.zer0m1nd.thaumacont.base.research;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
class BookLocationStoreTest {
    @TempDir Path directory;
    @Test void persistsAcrossOpeningsAndSeparatesPlayersAndWorlds() throws Exception {
        var file=directory.resolve("locations.json");var store=new BookLocationStore(file);var location=new ResearchBookNavigation.Location("ARTIFICE",12.5,-18.25);
        store.save("server/player1",location);store.save("server/player2",new ResearchBookNavigation.Location("BASICS",0,0));
        assertEquals(location,new BookLocationStore(file).load("server/player1").orElseThrow());assertTrue(store.load("different-world/player1").isEmpty());
        var zoomed=new ResearchBookNavigation.Location("ARTIFICE",12.5,-18.25,0.75);
        store.save("server/zoomed",zoomed);assertEquals(zoomed,new BookLocationStore(file).load("server/zoomed").orElseThrow());
        // Legacy files without zoom default cleanly to 1.0.
        Files.writeString(file,"{\"server/legacy\":{\"category\":\"BASICS\",\"x\":4.0,\"y\":-6.0}}");
        assertEquals(new ResearchBookNavigation.Location("BASICS",4.0,-6.0,1.0),new BookLocationStore(file).load("server/legacy").orElseThrow());
        Files.writeString(file,"broken");assertTrue(store.load("server/player1").isEmpty());store.save("server/player1",location);assertEquals(location,store.load("server/player1").orElseThrow());
        assertFalse(store.hasSeenFirstMeet("server/player1"));
        store.markSeenFirstMeet("server/player1");
        assertTrue(new BookLocationStore(file).hasSeenFirstMeet("server/player1"));
        assertFalse(store.hasSeenFirstMeet("server/player2"));
        // Saving navigation location preserves seenFirstMeet.
        store.save("server/player1", new ResearchBookNavigation.Location("BASICS", 1, 2, 1.25));
        assertTrue(new BookLocationStore(file).hasSeenFirstMeet("server/player1"));
        assertEquals(new ResearchBookNavigation.Location("BASICS", 1, 2, 1.25), new BookLocationStore(file).load("server/player1").orElseThrow());
    }
}

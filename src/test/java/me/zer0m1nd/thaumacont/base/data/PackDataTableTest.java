package me.zer0m1nd.thaumacont.base.data;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import me.zer0m1nd.thaumacont.base.api.data.PackDataProblems;
import me.zer0m1nd.thaumacont.base.api.data.PackDataTable;
import me.zer0m1nd.thaumacont.base.api.data.PackFields;
import static org.junit.jupiter.api.Assertions.*;

class PackDataTableTest {
    @TempDir Path root;

    private PathPackResources pack(String name, String filename, String rows) throws Exception {
        Path directory = root.resolve(name);
        Path file = directory.resolve("data/test/pack_table_regression/" + filename + ".json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"format\":1,\"script_lines\":[null,null,\"pack.js#12\"],\"entries\":[" + rows + "]}");
        Files.writeString(directory.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":15,\"description\":\"fixture\"}}");
        return new PathPackResources(name, directory, false);
    }

    @Test void mergeAcrossPackAndFilePriorityPreservesValidRowsAndReplacesClientSnapshots() throws Exception {
        var table = PackDataTable.register("pack_table_regression", true, row -> PackFields.integer(row, "value", 0, 10));
        var lower = pack("lower", "z_defaults", """
                {"id":"keep","value":1},{"id":"deleted","value":2},{"id":"other","value":3}
                """);
        var upper = pack("upper", "a_edits", """
                {"id":"keep","patch":true,"value":4},{"id":"deleted","remove":true},
                {"id":"keep","patch":true,"value":99},{"id":"orphan","patch":true,"value":2}
                """);
        try (var manager = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(lower, upper))) {
            table.reload(manager);
        }
        assertEquals(Map.of("keep", 4, "other", 3), table.server());
        assertTrue(PackDataProblems.latest().stream().anyMatch(problem -> problem.contains("upper/test:pack_table_regression/a_edits.json (pack.js#12)") && problem.contains("id=keep") && problem.contains("value")));
        assertTrue(PackDataProblems.latest().stream().anyMatch(problem -> problem.contains("id=orphan")));
        table.acceptServerRows(table.networkRows());
        assertEquals(table.server(), table.client());
        var broken = JsonParser.parseString("[{\"id\":\"a\",\"value\":3},{\"id\":\"a\",\"value\":4}]").getAsJsonArray();
        assertThrows(IllegalArgumentException.class, () -> table.acceptServerRows(broken));
        assertEquals(4, table.client().get("keep"));
        try (var manager = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(lower))) {
            table.reload(manager);
        }
        assertEquals(1, table.server().get("keep"));
        assertTrue(PackDataProblems.latest().stream().noneMatch(problem -> problem.contains("pack_table_regression")));
        table.acceptServerRows(table.networkRows());
        assertEquals(2, table.client().get("deleted"));
        table.clearClient();
        assertTrue(table.client().isEmpty());
    }
}

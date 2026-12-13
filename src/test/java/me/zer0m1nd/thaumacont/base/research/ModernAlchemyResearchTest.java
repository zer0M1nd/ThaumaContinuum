package me.zer0m1nd.thaumacont.base.research;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ModernAlchemyResearchTest {
    @Test void baseResourcesDoNotRequestTc6OrRegisterOmniverseResearch() throws Exception {
        assertFalse(Files.exists(Path.of("src/main/resources/data/thaumacontinuum/thaumacontinuum/original_resources.json")));
        assertFalse(Files.exists(Path.of("src/main/resources/data/thaumacontinuum/research_catalog/modern_alchemy.json")));
        assertFalse(Files.readString(Path.of("src/main/java/me/zer0m1nd/thaumacont/base/content/TCItems.java")).contains("alchemical_brass_ingot"));
    }
}

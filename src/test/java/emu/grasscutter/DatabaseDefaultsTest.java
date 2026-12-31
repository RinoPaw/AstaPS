package emu.grasscutter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
class DatabaseDefaultsTest {
    @Test
    void composeUsesTheBundledServiceForBothStores() {
        var database = Grasscutter.createDefaultConfig("mongodb-run").databaseInfo;

        assertEquals("mongodb://mongodb-run:27017", database.server.connectionUri);
        assertEquals("mongodb://mongodb-run:27017", database.game.connectionUri);
    }

    @Test
    void missingOrBlankHostKeepsLocalDefaults() {
        for (String host : new String[] {null, "", " "}) {
            var database = Grasscutter.createDefaultConfig(host).databaseInfo;

            assertEquals("mongodb://localhost:27017", database.server.connectionUri);
            assertEquals("mongodb://localhost:27017", database.game.connectionUri);
        }
    }
}

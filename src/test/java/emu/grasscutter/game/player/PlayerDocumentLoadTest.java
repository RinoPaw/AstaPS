package emu.grasscutter.game.player;

import static org.junit.jupiter.api.Assertions.*;

import com.mongodb.client.MongoClients;
import dev.morphia.Morphia;
import dev.morphia.mapping.MapperOptions;
import emu.grasscutter.GameConstants;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.excels.codex.CodexReliquaryData;
import emu.grasscutter.database.MorphiaDocuments;
import emu.grasscutter.game.props.PlayerProperty;
import emu.grasscutter.utils.JsonUtils;
import java.util.List;
import java.util.Set;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class PlayerDocumentLoadTest {
    @SuppressWarnings("removal")
    private static Player decode(Document fields) {
        // Use the real codec and @PostLoad callbacks. No collection or running database is needed.
        try (var client = MongoClients.create("mongodb://127.0.0.1:1")) {
            var store = Morphia.createDatastore(
                    client, "test", MapperOptions.builder().storeEmpties(true).build());
            store.getMapper().map(Player.class);
            return MorphiaDocuments.fromDocument(store, Player.class, fields);
        }
    }

    @Test
    void missingTeamManagerDoesNotPreventPlayerDecode() {
        var player = decode(new Document("_id", 42));
        assertSame(player, player.getTeamManager().getPlayer());
        assertSame(player, player.getProgressManager().getPlayer());
        assertNotNull(player.getCodex());
        assertEquals(GameConstants.DEFAULT_TEAMS, player.getTeamManager().getTeams().size());
        assertNotNull(player.getTeamManager().getCurrentTeamInfo());
    }

    @Test
    void absentTeamsAndStaleSelectionFallBackToAUsableDefault() {
        var team = new Document("currentTeamIndex", 99);
        var player = decode(new Document("_id", 43).append("teamManager", team));
        assertEquals(1, player.getTeamManager().getCurrentTeamId());
        assertNotNull(player.getTeamManager().getCurrentTeamInfo());
    }

    @Test
    void staleSelectionPrefersAnExistingPopulatedParty() {
        var saved = new Document("avatars", List.of(17, 21));
        var teams = new Document("1", new Document()).append("5", saved);
        var team = new Document("teams", teams).append("currentTeamIndex", 2)
                .append("currentCharacterIndex", 3);
        var player = decode(new Document("_id", 45).append("teamManager", team));
        assertEquals(5, player.getTeamManager().getCurrentTeamId());
        assertEquals(0, player.getTeamManager().getCurrentCharacterIndex());
        assertEquals(List.of(17, 21), player.getTeamManager().getCurrentTeamInfo().getAvatars());
    }

    @Test
    void nullPartyFieldsAreUsableAfterDecode() {
        var partial = new Document("name", null).append("avatars", null);
        var teams = new Document("1", partial).append("2", null);
        var team = new Document("teams", teams).append("currentTeamIndex", 1);
        var player = decode(new Document("_id", 46).append("teamManager", team));
        var manager = player.getTeamManager();
        assertNotNull(manager.getTeams().get(2));
        assertEquals("", manager.getCurrentTeamInfo().getName());
        assertTrue(manager.getCurrentTeamInfo().getAvatars().isEmpty());
    }

    @Test
    void partialPropertiesAndCustomTeamsRetainStoredValuesAndSelection() {
        var custom = new Document("name", "saved").append("avatars", List.of(17, 21));
        var teams = new Document("5", custom).append("2", new Document("name", "second"));
        var team = new Document("teams", teams).append("currentTeamIndex", 5);
        var level = PlayerProperty.PROP_PLAYER_LEVEL;
        var props = new Document(Integer.toString(level.getId()), 41).append("999999", 19);
        var player = decode(new Document("_id", 44).append("teamManager", team).append("properties", props));
        var manager = player.getTeamManager();
        assertEquals(5, manager.getCurrentTeamId());
        assertEquals("saved", manager.getCurrentTeamInfo().getName());
        assertEquals(List.of(17, 21), manager.getCurrentTeamInfo().getAvatars());
        assertEquals("second", manager.getTeams().get(2).getName());
        for (int id = 1; id <= GameConstants.DEFAULT_TEAMS; id++) {
            assertNotNull(manager.getTeams().get(id));
        }
        assertEquals(41, player.getProperty(level));
        assertEquals(19, player.getProperties().get(999999));
        assertEquals(0, player.getProperty(PlayerProperty.PROP_PLAYER_EXP));
    }

    private static final class RecordingPlayer extends Player {
        int saves;

        @Override
        public void save() {
            saves++;
        }
    }

    @Test
    void attachingAnUnchangedCodexDoesNotQueueWrites() {
        var player = new RecordingPlayer();
        var codex = new PlayerCodex();
        codex.getUnlockedReliquary().add(710);
        codex.setPlayer(player);
        codex.setPlayer(player);
        assertEquals(0, player.saves);
    }

    @Test
    void legacyIdsAndNewSuitUnlocksSaveOnceAndStayIdempotent() {
        var player = new RecordingPlayer();
        var codex = new PlayerCodex();
        codex.getUnlockedReliquary().addAll(Set.of(711, 712, 720, 730, 740, 750));
        var suit = JsonUtils.decode(
                """
                {"id":98765,"cupId":710,"leatherId":720,"capId":730,"flowerId":740,"sandId":750}
                """, CodexReliquaryData.class);
        var suits = GameData.getCodexReliquaryArrayList();
        suits.add(suit);
        try {
            codex.setPlayer(player);
            assertEquals(Set.of(710, 720, 730, 740, 750), codex.getUnlockedReliquary());
            assertTrue(codex.getUnlockedReliquarySuitCodex().contains(98765));
            assertEquals(1, player.saves);
            codex.setPlayer(player);
            assertEquals(1, player.saves);
            codex.getUnlockedReliquarySuitCodex().remove(98765);
            codex.setPlayer(player);
            assertEquals(2, player.saves);
        } finally {
            suits.remove(suit);
        }
    }
}

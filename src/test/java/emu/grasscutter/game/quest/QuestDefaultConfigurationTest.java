package emu.grasscutter.game.quest;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.config.ConfigContainer;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.utils.JsonUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class QuestDefaultConfigurationTest {
    @Test
    void freshConfigMakesQuestingActiveWithoutEnablingTheLoginSweep() {
        var fresh = JsonUtils.decode("{}", ConfigContainer.class);
        var previous = Grasscutter.getConfig().server.game.gameOptions.questing;
        boolean previousScripts = Grasscutter.getConfig().server.game.enableScriptInBigWorld;
        try {
            Grasscutter.getConfig().server.game.gameOptions.questing =
                    fresh.server.game.gameOptions.questing;
            Grasscutter.getConfig().server.game.enableScriptInBigWorld =
                    fresh.server.game.enableScriptInBigWorld;
            var quest =
                    new GameQuest(
                            null,
                            JsonUtils.decode(
                                    "{subId:35101,mainId:351,finishCond:[],failCond:[]}",
                                    QuestData.class));

            assertTrue(QuestManager.isQuestingActive());
            assertTrue(QuestManager.isQuestVisible(quest));
            assertFalse(Grasscutter.getConfig().server.game.gameOptions.questing.triggerAllOnLogin);

            Grasscutter.getConfig().server.game.gameOptions.questing.enabled = false;
            assertFalse(QuestManager.isQuestingActive());
            assertFalse(QuestManager.isQuestVisible(quest));

            Grasscutter.getConfig().server.game.gameOptions.questing.enabled = true;
            Grasscutter.getConfig().server.game.enableScriptInBigWorld = false;
            assertFalse(QuestManager.isQuestingActive());
            assertFalse(QuestManager.isQuestVisible(quest));
        } finally {
            Grasscutter.getConfig().server.game.gameOptions.questing = previous;
            Grasscutter.getConfig().server.game.enableScriptInBigWorld = previousScripts;
        }
    }

    @Test
    void explicitOptOutAndLegacyQuestOptionsSurviveConfigLoading() {
        for (String name : new String[] {"questing", "questOptions"}) {
            var config =
                    JsonUtils.decode(
                            "{server:{game:{gameOptions:{"
                                    + name
                                    + ":{enabled:false}}}}}",
                            ConfigContainer.class);
            assertFalse(config.server.game.gameOptions.questing.enabled);
            assertFalse(config.server.game.gameOptions.questing.triggerAllOnLogin);
        }
    }
}

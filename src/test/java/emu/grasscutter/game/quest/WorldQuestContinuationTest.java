package emu.grasscutter.game.quest;

import static emu.grasscutter.config.Configuration.GAME_OPTIONS;
import static emu.grasscutter.config.Configuration.SERVER;
import static emu.grasscutter.game.quest.enums.QuestState.*;
import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.MainQuestData;
import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.enums.QuestCond;
import emu.grasscutter.game.world.TestWorld;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class WorldQuestContinuationTest {
    private static final int MAIN = 10009, FROM = 1000903, TO = 1000905;
    private final Gson gson = new Gson();
    private final Map<Integer, QuestData> previous = new HashMap<>();
    private MainQuestData oldMain;
    private boolean questing, scripts;
    private GameMainQuest parent;
    private QuestManager manager;
    private int starts;

    @BeforeEach
    void setup() {
        questing = GAME_OPTIONS.questing.enabled;
        scripts = SERVER.game.enableScriptInBigWorld;
        GAME_OPTIONS.questing.enabled = true;
        SERVER.game.enableScriptInBigWorld = true;
        var player = new TestWorld.TestPlayer();
        manager = player.getQuestManager();
        oldMain = GameData.getMainQuestDataMap().get(MAIN);
        parent = new GameMainQuest(player, MAIN) {
            @Override public void save() {}
        };
        parent.getChildQuests().clear();
        manager.getMainQuests().put(MAIN, parent);
        definition("", "WQ");
        child(FROM, 3, 0).setState(QUEST_STATE_FINISHED);
        child(TO, 5, 0);
    }

    @AfterEach
    void restore() {
        GAME_OPTIONS.questing.enabled = questing;
        SERVER.game.enableScriptInBigWorld = scripts;
        if (oldMain == null) GameData.getMainQuestDataMap().remove(MAIN);
        else GameData.getMainQuestDataMap().put(MAIN, oldMain);
        previous.forEach((id, value) -> {
            if (value == null) GameData.getQuestDataMap().remove(id);
            else GameData.getQuestDataMap().put(id, value);
        });
    }

    private void definition(String extra, String type) {
        GameData.getMainQuestDataMap().put(MAIN, gson.fromJson(
                "{id:10009,type:'" + type + "',subQuests:[{subId:1000903,order:3},"
                        + "{subId:1000905,order:5}" + extra + "]}", MainQuestData.class));
    }

    private GameQuest child(int id, int order, int gate) {
        var data = gson.fromJson("{mainId:10009,subId:" + id + ",order:" + order
                + ",acceptCond:[{type:'QUEST_COND_STATE_EQUAL',param:[" + gate + ",3]}],"
                + "finishCond:[{type:'QUEST_CONTENT_COMPLETE_TALK',param:[7,0]}],failCond:[]}",
                QuestData.class);
        if (!previous.containsKey(id)) previous.put(id, GameData.getQuestDataMap().get(id));
        GameData.getQuestDataMap().put(id, data);
        var child = new GameQuest(parent, data) {
            @Override public void start() {
                starts++;
                setState(QUEST_STATE_UNFINISHED);
            }
        };
        parent.getChildQuests().put(id, child);
        return child;
    }

    private void fire() {
        manager.triggerEvent(QuestCond.QUEST_COND_STATE_EQUAL, "", FROM, 3);
    }

    @Test
    void onlyStartsTheReviewedObjectiveOnce() {
        fire();
        fire();
        assertEquals(1, starts);
        assertEquals(QUEST_STATE_UNFINISHED, parent.getChildQuestById(TO).getState());
        assertEquals(0, parent.getChildQuestById(TO).getFinishProgressList()[0]);
    }

    @Test
    void loginRechecksAStoredCompletionWithoutStartingASecondCopy() {
        parent.checkProgress();
        manager.flushPendingEvents();
        assertEquals(1, starts);
        fire();
        assertEquals(1, starts);
    }

    @Test
    void staleLoginSnapshotCannotStartAReplacementParentsChild() {
        var stale = parent;
        parent = new GameMainQuest(manager.getPlayer(), MAIN);
        parent.getChildQuests().clear();
        manager.getMainQuests().put(MAIN, parent);
        for (var original : stale.getChildQuests().values()) {
            var copy = new GameQuest(parent, original.getQuestData()) {
                @Override public void start() {
                    starts++;
                    setState(QUEST_STATE_UNFINISHED);
                }
            };
            parent.getChildQuests().put(copy.getSubQuestId(), copy);
        }
        stale.checkProgress();
        manager.flushPendingEvents();
        assertEquals(0, starts);
        assertEquals(QUEST_STATE_UNSTARTED, parent.getChildQuestById(TO).getState());
    }

    @Test
    void rewoundAndFailedStepsRejectStaleEvents() {
        for (var state : List.of(QUEST_STATE_UNFINISHED, QUEST_STATE_UNSTARTED, QUEST_STATE_FAILED)) {
            parent.getChildQuestById(FROM).setState(state);
            fire();
        }
        parent.getChildQuestById(FROM).setState(QUEST_STATE_FINISHED);
        parent.getChildQuestById(TO).setState(QUEST_STATE_FAILED);
        fire();
        assertEquals(0, starts);
    }

    @Test
    void existingPrerequisitesOrMissingObjectivesAreNeverOverridden() {
        child(TO, 5, 9);
        fire();
        child(TO, 5, 0).getQuestData().getFinishCond().clear();
        fire();
        assertEquals(0, starts);
    }

    @Test
    void changedOrderOrAnActiveBranchDisablesRecovery() {
        definition(",{subId:1000904,order:4}", "WQ");
        child(1000904, 4, 0);
        fire();
        definition(",{subId:1000904,order:1}", "WQ");
        child(1000904, 1, 0).setState(QUEST_STATE_UNFINISHED);
        fire();
        assertEquals(0, starts);
    }

    @Test
    void nonWorldQuestsAndDisabledQuestingDoNotStart() {
        definition("", "EQ");
        fire();
        definition("", "WQ");
        GAME_OPTIONS.questing.enabled = false;
        fire();
        assertEquals(0, starts);
    }
}

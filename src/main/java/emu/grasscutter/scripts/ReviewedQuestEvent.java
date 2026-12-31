package emu.grasscutter.scripts;

import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.GameQuest;
import emu.grasscutter.game.quest.QuestManager;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.enums.QuestState;
import emu.grasscutter.game.world.Scene;
import emu.grasscutter.scripts.constants.EventType;
import emu.grasscutter.scripts.data.SceneTrigger;
import emu.grasscutter.scripts.data.ScriptArgs;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Missing scene notifications for reviewed active listeners, never a general quest broadcast. */
public final class ReviewedQuestEvent extends ScriptArgs {
    private record Route(int parent, int scene, int group, int event, String name) {}

    private static final Map<Integer, List<Route>> ROUTES = load();
    private final GameQuest quest;
    private final SceneTrigger listener;
    private final QuestState phase;
    private final long activation;

    private ReviewedQuestEvent(GameQuest quest, Route route, SceneTrigger listener, QuestState phase) {
        super(route.group(), route.event(), quest.getSubQuestId(),
                phase == QuestState.QUEST_STATE_FINISHED ? 1 : 0);
        setEventSource(quest.getSubQuestId());
        this.quest = quest;
        this.listener = listener;
        this.phase = phase;
        this.activation = quest.getActivationSerial();
    }

    private static Map<Integer, List<Route>> load() {
        var stream = ReviewedQuestEvent.class.getResourceAsStream("/quests/scene-listeners.tsv");
        if (stream == null) return Map.of();
        var index = new HashMap<Integer, List<Route>>();
        try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                var fields = line.split("\\t", -1);
                int main = Integer.parseInt(fields[0]);
                int id = Integer.parseInt(fields[1]);
                int scene = Integer.parseInt(fields[2]);
                int group = Integer.parseInt(fields[3]);
                int event = switch (fields[4]) {
                    case "START" -> EventType.EVENT_QUEST_START;
                    case "FINISH" -> EventType.EVENT_QUEST_FINISH;
                    default -> throw new IllegalArgumentException(line);
                };
                var routes = index.computeIfAbsent(id, ignored -> new ArrayList<>());
                var route = new Route(main, scene, group, event, fields[5]);
                if (main <= 0 || id <= 0 || scene <= 0 || group <= 0
                        || fields[5].isBlank() || routes.contains(route))
                    throw new IllegalArgumentException(line);
                routes.add(route);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return index;
    }

    public static void onStart(GameQuest quest) {
        send(quest, QuestState.QUEST_STATE_UNFINISHED, EventType.EVENT_QUEST_START,
                quest.getQuestData().getBeginExec());
    }

    public static void onFinish(GameQuest quest) {
        send(quest, QuestState.QUEST_STATE_FINISHED, EventType.EVENT_QUEST_FINISH,
                quest.getQuestData().getFinishExec());
    }

    private static void send(GameQuest quest, QuestState phase, int event,
            List<QuestData.QuestExecParam> actions) {
        var routes = ROUTES.get(quest.getSubQuestId());
        if (routes == null || quest.getState() != phase || !QuestManager.isQuestingActive()) return;
        var owner = quest.getOwner();
        var scene = owner == null ? null : owner.getScene();
        if (scene == null || scene.getWorld() == null || scene.getWorld() != owner.getWorld()
                || scene.getWorld().getHost() != owner) return;
        var scripts = scene.getScriptManager();
        if (scripts == null || scripts.isDestroyed()) return;
        for (var route : routes) {
            if (route.parent() != quest.getMainQuestId() || route.scene() != scene.getId()
                    || route.event() != event || alreadyNotified(route, actions)) continue;
            for (var trigger : scripts.getTriggersByEvent(event)) {
                if (trigger.getCurrentGroup() == null || trigger.getCurrentGroup().id != route.group()
                        || !route.name().equals(trigger.getName())
                        || !Integer.toString(quest.getSubQuestId()).equals(trigger.getSource())
                        || trigger.getAction() == null || trigger.getAction().isBlank()) continue;
                scripts.callEvent(new ReviewedQuestEvent(quest, route, trigger, phase));
                break;
            }
        }
    }

    // A pack may have regained an explicit action since review. Defer to that action.
    private static boolean alreadyNotified(Route route, List<QuestData.QuestExecParam> actions) {
        if (actions == null) return false;
        for (var action : actions) {
            if (action == null || action.getType() != QuestExec.QUEST_EXEC_NOTIFY_GROUP_LUA) continue;
            var p = action.getParam();
            if (p == null || p.length < 2 || p[0] == null || p[1] == null) continue;
            try {
                if (Integer.parseInt(p[0].trim()) != route.scene()) continue;
                for (String id : p[1].split(",")) {
                    if (Integer.parseInt(id.trim()) == route.group()) return true;
                }
            } catch (NumberFormatException invalid) {
                return true; // Do not guess around malformed explicit actions.
            }
        }
        return false;
    }

    // Revalidate at delivery. A replacement trigger or an unrelated wildcard in
    // the same group must never inherit a queued notification.
    boolean accepts(Scene scene, SceneTrigger trigger) {
        return trigger == listener && quest.getState() == phase
                && (phase != QuestState.QUEST_STATE_UNFINISHED || !quest.getMainQuest().isFinished())
                && Integer.toString(quest.getSubQuestId()).equals(trigger.getSource())
                && quest.getActivationSerial() == activation && QuestManager.isQuestingActive()
                && quest.getOwner().getScene() == scene
                && scene.getWorld().getHost() == quest.getOwner()
                && scene.getWorld() == quest.getOwner().getWorld()
                && quest.getOwner().getQuestManager().getMainQuestById(quest.getMainQuestId())
                        == quest.getMainQuest()
                && quest.getMainQuest().getChildQuestById(quest.getSubQuestId()) == quest;
    }
}

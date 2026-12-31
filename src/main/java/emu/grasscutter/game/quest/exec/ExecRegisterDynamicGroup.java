package emu.grasscutter.game.quest.exec;

import emu.grasscutter.data.excels.quest.QuestData;
import emu.grasscutter.game.quest.*;
import emu.grasscutter.game.quest.enums.QuestExec;
import emu.grasscutter.game.quest.handlers.QuestExecHandler;
import java.util.LinkedHashSet;

@QuestValueExec(QuestExec.QUEST_EXEC_REGISTER_DYNAMIC_GROUP)
public class ExecRegisterDynamicGroup extends QuestExecHandler {

    private record Registration(int scene, int group) {}

    @Override
    public boolean execute(
            GameQuest quest, QuestData.QuestExecParam condition, String... params) {
        if (quest == null || quest.getOwner() == null || params == null || params.length < 2
                || params[0] == null || params[1] == null) return false;
        var scenes = params[0].split(",", -1);
        var groups = params[1].split(",", -1);
        if (scenes.length != groups.length) return false;

        // Pair by position before deduplicating. Several groups can share one scene.
        var registrations = new LinkedHashSet<Registration>();
        try {
            for (int i = 0; i < scenes.length; i++) {
                int scene = Integer.parseInt(scenes[i].trim());
                int group = Integer.parseInt(groups[i].trim());
                if (scene <= 0 || group <= 0) return false;
                registrations.add(new Registration(scene, group));
            }
        } catch (NumberFormatException e) {
            return false;
        }

        var parent = quest.getMainQuest();
        boolean success = true;
        boolean changed = false;
        for (var entry : registrations) {
            if (AmberFlightExamSupport.ownsGroup(quest, entry.scene(), entry.group())) {
                AmberFlightExamSupport.ensure(quest);
                continue;
            }
            var world = quest.getOwner().getWorld();
            var scene = world == null ? null : world.getSceneById(entry.scene());
            int suite = scene == null ? -1 : scene.loadDynamicGroup(entry.group());
            if (suite < 0) {
                success = false;
                continue;
            }
            changed |= parent.rememberRegisteredGroup(QuestGroupSuite.of()
                    .scene(entry.scene()).group(entry.group()).suite(suite).build());
        }
        if (changed) parent.save();
        return success;
    }
}

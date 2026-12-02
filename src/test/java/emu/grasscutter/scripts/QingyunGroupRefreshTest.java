package emu.grasscutter.scripts;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.scripts.constants.EventType;
import emu.grasscutter.scripts.data.ScriptArgs;
import org.junit.jupiter.api.Test;

final class QingyunGroupRefreshTest {
    @Test
    void onlyTheRecursiveRefreshFromTheAuthoredQingyunCreateEventIsSuppressed() {
        int group = 133103157;
        var create = new ScriptArgs(group, EventType.EVENT_GADGET_CREATE, 157001);
        assertTrue(ScriptLib.isQingyunCreationRefresh(3, group, 1, create));
        assertFalse(ScriptLib.isQingyunCreationRefresh(3, group, 0, create));
        assertFalse(ScriptLib.isQingyunCreationRefresh(3, group, 2, create));
        assertFalse(ScriptLib.isQingyunCreationRefresh(3, group + 1, 1, create));
        assertFalse(ScriptLib.isQingyunCreationRefresh(4, group, 1, create));
        assertFalse(
                ScriptLib.isQingyunCreationRefresh(
                        3, group, 1, new ScriptArgs(group, EventType.EVENT_GADGET_CREATE, 157005)));
        assertFalse(
                ScriptLib.isQingyunCreationRefresh(
                        3, group, 1, new ScriptArgs(group, EventType.EVENT_GROUP_REFRESH)));
        assertFalse(ScriptLib.isQingyunCreationRefresh(3, group, 1, null));
    }
}

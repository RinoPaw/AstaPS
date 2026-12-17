package emu.grasscutter.game.beyond;

import static org.junit.jupiter.api.Assertions.*;

import com.google.protobuf.CodedInputStream;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.net.proto.BeyondHandbookTaskStatusOuterClass.BeyondHandbookTaskStatus;
import emu.grasscutter.server.packet.send.PacketBeyondHandbookDataNotify;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class BeyondHandbookTest {
    @Test
    @Tag("integration") // Requires the external resource pack.
    void initialGuideContainsTheTenActiveResourceTasksWithoutClaimingUnearnedProgress()
            throws Exception {
        var state = BeyondHandbook.initialState();
        assertEquals(
                IntStream.rangeClosed(1, 10).boxed().toList(),
                state.getTaskListList().stream().map(t -> t.getTaskId()).toList());
        assertTrue(
                state.getTaskListList().stream()
                        .allMatch(t ->
                                t.getStatus() == BeyondHandbookTaskStatus.BeyondHandbookTaskStatus_UNFINISHED
                                        && t.getWatcherInfoListCount() > 0
                                        && t.getWatcherInfoListList().stream()
                                                .allMatch(w -> w.getCurProgress() == 0)));
        assertEquals(
                17,
                state.getTaskListList().stream()
                        .mapToInt(t -> t.getWatcherInfoListCount())
                        .sum());
        assertEquals(0, state.getDJHAKIOBGMN());
        assertFalse(state.getOMBGIAGJANB());
        assertFalse(state.getDAFFOEIKLIN());

        var packet = new PacketBeyondHandbookDataNotify();
        assertEquals(24285, packet.getOpcode());
        var wire = CodedInputStream.newInstance(packet.getData());
        assertEquals(114, wire.readTag()); // Native task collection at field 14, wire type 2.
        var task = CodedInputStream.newInstance(wire.readByteArray());
        assertEquals(8, task.readTag()); // Native task ID at field 1.
        assertEquals(1, task.readUInt32());
        for (int id : List.of(120000, 120001, 120002)) {
            assertEquals(26, task.readTag()); // Native watcher list at field 3.
            var watcher = CodedInputStream.newInstance(task.readByteArray());
            assertEquals(8, watcher.readTag());
            assertEquals(id, watcher.readUInt32());
            assertTrue(watcher.isAtEnd());
        }
        assertTrue(task.isAtEnd());
    }
}

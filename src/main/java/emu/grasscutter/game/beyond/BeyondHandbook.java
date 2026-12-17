package emu.grasscutter.game.beyond;

import com.google.gson.JsonParser;
import emu.grasscutter.Grasscutter;
import emu.grasscutter.net.proto.BeyondHandbookTaskOuterClass.BeyondHandbookTask;
import emu.grasscutter.net.proto.BeyondHandbookDataNotifyOuterClass.BeyondHandbookDataNotify;
import emu.grasscutter.net.proto.BeyondHandbookWatcherInfo._BeyondHandbookWatcherInfo;
import emu.grasscutter.utils.FileUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.TreeMap;

/** Initial local handbook state. Level scoring, watcher updates and rewards are not implemented. */
public final class BeyondHandbook {
    private BeyondHandbook() {}

    private static final class InitialState {
        static final BeyondHandbookDataNotify DATA = load();

        private static BeyondHandbookDataNotify load() {
            try {
                var watchers = new HashSet<Integer>();
                try (var reader =
                        Files.newBufferedReader(
                                FileUtils.getExcelPath(
                                        "BeyondHandbookWatcherExcelConfigData.json"))) {
                    for (var element : JsonParser.parseReader(reader).getAsJsonArray()) {
                        watchers.add(element.getAsJsonObject().get("id").getAsInt());
                    }
                }
                var tasks = new TreeMap<Integer, BeyondHandbookTask>();
                try (var reader =
                        Files.newBufferedReader(
                                FileUtils.getExcelPath("BeyondHandbookExcelConfigData.json"))) {
                    for (var element : JsonParser.parseReader(reader).getAsJsonArray()) {
                        var row = element.getAsJsonObject();
                        if (row.has("isDisuse") && row.get("isDisuse").getAsBoolean()) continue;
                        int id = row.get("KGEHGPFLIBH").getAsInt();
                        var task = BeyondHandbookTask.newBuilder().setTaskId(id);
                        for (var watcher : row.getAsJsonArray("watcherIdList")) {
                            int watcherId = watcher.getAsInt();
                            if (!watchers.contains(watcherId))
                                throw new IllegalStateException(
                                        "Missing Beyond handbook watcher " + watcherId);
                            task.addWatcherInfoList(
                                    _BeyondHandbookWatcherInfo.newBuilder().setWatcherId(watcherId));
                        }
                        tasks.put(id, task.build());
                    }
                }
                return BeyondHandbookDataNotify.newBuilder().addAllTaskList(tasks.values()).build();
            } catch (IOException | RuntimeException error) {
                Grasscutter.getLogger().warn("Cannot load Beyond handbook tasks", error);
                return BeyondHandbookDataNotify.getDefaultInstance();
            }
        }
    }

    public static BeyondHandbookDataNotify initialState() {
        return InitialState.DATA;
    }
}

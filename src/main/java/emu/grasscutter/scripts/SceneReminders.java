package emu.grasscutter.scripts;

import com.google.protobuf.MessageLite;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.world.Position;
import emu.grasscutter.game.world.Scene;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.ShowClientTutorialNotifyOuterClass.ShowClientTutorialNotify;
import emu.grasscutter.net.proto.ShowTemplateReminderNotifyOuterClass.ShowTemplateReminderNotify;
import emu.grasscutter.server.packet.send.PacketDungeonShowReminderNotify;
import java.util.*;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;

/** Select recipients within the originating scene. No quest progress or tutorial unlocks. */
final class SceneReminders {
    private SceneReminders() {}

    private static int deliver(
            SceneScriptManager scripts, Predicate<Player> audience, Supplier<BasePacket> packet) {
        if (scripts == null || scripts.isDestroyed()) return -1;
        Scene scene = scripts.getScene();
        if (scene == null) return -1;
        for (var player : scene.getPlayers()) {
            if (player.getScene() == scene && audience.test(player)) player.sendPacket(packet.get());
        }
        return 0;
    }

    private static Supplier<BasePacket> notify(int opcode, MessageLite message) {
        return () -> {
            var packet = new BasePacket(opcode);
            packet.setData(message);
            return packet;
        };
    }

    // Reject holes, keys and invalid elements before sending anything. In particular a broken
    // recipient list must never be interpreted as a request to notify everyone.
    private static List<Integer> vector(LuaValue value, boolean uids) {
        if (!(value instanceof LuaTable table)) return null;
        var values = new ArrayList<Integer>();
        int size = table.keyCount();
        for (int i = 1; i <= size; i++) {
            var item = table.rawget(i);
            if (item.type() != LuaValue.TNUMBER || item.todouble() != item.toint()
                    || (uids && item.toint() <= 0)) return null;
            values.add(item.toint());
        }
        return values;
    }

    private static Predicate<Player> listed(List<Integer> ids) {
        var wanted = new HashSet<>(ids);
        return player -> wanted.contains(player.getUid());
    }

    static int byUid(SceneScriptManager scripts, LuaValue recipients, int id) {
        var ids = vector(recipients, true);
        if (id <= 0 || ids == null) return -1;
        return deliver(scripts, listed(ids), () -> new PacketDungeonShowReminderNotify(id));
    }

    static int radius(SceneScriptManager scripts, int id, LuaTable center, double radius) {
        if (id <= 0 || center == null || !Double.isFinite(radius) || radius < 0) return -1;
        var x = center.get("x");
        var y = center.get("y");
        var z = center.get("z");
        for (var coordinate : List.of(x, y, z)) {
            if (coordinate.type() != LuaValue.TNUMBER || !Float.isFinite(coordinate.tofloat()))
                return -1;
        }
        var origin = new Position(x.tofloat(), y.tofloat(), z.tofloat());
        return deliver(scripts, p -> p.getPosition() != null
                && p.getPosition().computeDistance(origin) <= radius,
                () -> new PacketDungeonShowReminderNotify(id));
    }

    static int tutorial(SceneScriptManager scripts, int id, LuaValue recipients) {
        var ids = vector(recipients, true);
        if (id <= 0 || ids == null) return -1;
        Predicate<Player> targets = ids.isEmpty() ? p -> p == scripts.getScene().getHost() : listed(ids);
        return deliver(scripts, targets, notify(PacketOpcodes.ShowClientTutorialNotify,
                ShowClientTutorialNotify.newBuilder().setTutorialId(id).build()));
    }

    static int show(SceneScriptManager scripts, int id, LuaValue parameters) {
        var values = vector(parameters, false);
        if (id <= 0 || values == null) return -1;
        return template(scripts, p -> true, ShowTemplateReminderNotify.newBuilder()
                .setTemplateReminderId(id).addAllParamList(values));
    }

    static int assign(SceneScriptManager scripts, int id, LuaTable options) {
        if (id <= 0 || options == null) return -1;
        var ids = vector(options.get("uid_vec"), true);
        var actors = vector(options.get("param_uid_vec"), true);
        var values = vector(options.get("param_vec"), false);
        var cache = options.get("is_need_cache");
        if (ids == null || actors == null || values == null
                || (!cache.isnil() && !cache.isboolean())) return -1;
        return template(scripts, listed(ids), ShowTemplateReminderNotify.newBuilder()
                .setTemplateReminderId(id).addAllParamList(values).addAllParamUidList(actors)
                .setIsNeedCache(cache.toboolean()));
    }

    static int revoke(SceneScriptManager scripts, int id, LuaValue options) {
        if (id <= 0 || !(options instanceof LuaTable table)) return -1;
        // Both {uid} and {uid_vec={uid}} occur as caller conventions. Only {} is scene-wide.
        var nested = table.rawget("uid_vec");
        if (!nested.isnil() && table.keyCount() != 1) return -1;
        var ids = vector(nested.isnil() ? table : nested, true);
        if (ids == null) return -1;
        return template(scripts, table.keyCount() == 0 ? p -> true : listed(ids),
                ShowTemplateReminderNotify.newBuilder().setTemplateReminderId(id).setIsRevoke(true));
    }

    private static int template(SceneScriptManager scripts, Predicate<Player> audience,
            ShowTemplateReminderNotify.Builder message) {
        return deliver(scripts, audience, notify(PacketOpcodes.ShowTemplateReminderNotify,
                message.build()));
    }
}

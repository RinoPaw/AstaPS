package emu.grasscutter.net.packet;

import emu.grasscutter.*;
import emu.grasscutter.utils.JsonUtils;
import it.unimi.dsi.fastutil.ints.*;
import java.io.*;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.stream.Collectors;

public class PacketOpcodesUtils {
    public static final Set<Integer> LOOP_PACKETS =
            Set.of(
                    PacketOpcodes.PingReq,
                    PacketOpcodes.PingRsp,
                    PacketOpcodes.WorldPlayerRTTNotify,
                    PacketOpcodes.CombatInvocationsNotify,
                    PacketOpcodes.WorldOwnerBlossomScheduleInfoNotify,
                    PacketOpcodes.PlayerTimeNotify,
                    PacketOpcodes.PlayerGameTimeNotify,
                    PacketOpcodes.AvatarPropNotify,
                    PacketOpcodes.AvatarSatiationDataNotify,
                    PacketOpcodes.SceneTimeNotify,
                    PacketOpcodes.PlayerSetPauseReq,
                    PacketOpcodes.PlayerSetPauseRsp,
                    PacketOpcodes.UnionCmdNotify);
    private static final Int2ObjectMap<String> opcodeMap = new Int2ObjectOpenHashMap<>();
    private static final Map<String, Integer> nameMap = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    static {
        try {
            for (var field : PacketOpcodes.class.getFields()) {
                if (field.getType() != int.class || !Modifier.isStatic(field.getModifiers())) continue;
                int opcode = field.getInt(null);
                if (opcode <= 0) continue;
                String name = field.getName();
                String previous = opcodeMap.put(opcode, name);
                if (previous != null) {
                    throw new IllegalStateException("Duplicate CmdId " + opcode + " for " + previous + " and " + name);
                }
                nameMap.put(name, opcode);
            }
        } catch (IllegalAccessException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    public static String getOpcodeName(int opcode) {
        if (opcode <= 0) return "UNKNOWN";
        return opcodeMap.getOrDefault(opcode, "UNKNOWN");
    }

    public static int getOpcode(String name) {
        if (name == null || name.isBlank()) return -1;
        return nameMap.getOrDefault(name, -1);
    }

    /** protoc drops a leading underscore when deriving a Java file name. */
    static Class<?> loadProtocolClass(String name, boolean message) throws ClassNotFoundException {
        String suffix = message ? "$" + name : "";
        String prefix = "emu.grasscutter.net.proto.";
        try {
            return Class.forName(prefix + name + "OuterClass" + suffix);
        } catch (ClassNotFoundException missing) {
            if (!name.startsWith("_")) throw missing;
            return Class.forName(prefix + name.substring(1) + suffix);
        }
    }

    public static void dumpPacketIds() {
        try (var writer = new FileWriter("./PacketIds_" + GameConstants.VERSION + ".json")) {

            var packetIds =
                    opcodeMap.int2ObjectEntrySet().stream()
                            .filter(e -> e.getIntKey() > 0)
                            .collect(
                                    Collectors.toMap(
                                            Int2ObjectMap.Entry::getIntKey,
                                            Int2ObjectMap.Entry::getValue,
                                            (k, v) -> v,
                                            TreeMap::new));

            writer.write(JsonUtils.encode(packetIds));
            Grasscutter.getLogger().info("Dumped packet IDs.");
        } catch (IOException exception) {
            exception.printStackTrace();
        }
    }
}

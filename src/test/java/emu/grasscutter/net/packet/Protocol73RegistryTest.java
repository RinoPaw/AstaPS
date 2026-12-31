package emu.grasscutter.net.packet;

import static org.junit.jupiter.api.Assertions.*;

import com.google.protobuf.MessageLite;
import emu.grasscutter.Grasscutter;
import java.io.IOException;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

final class Protocol73RegistryTest {
    private static final Pattern COMMAND =
            Pattern.compile("(?m)^// CmdId: (\\d+)\\s+message (\\w+) \\{");

    private static Map<String, Integer> commandsInSchemas() throws IOException {
        var expected = new HashMap<String, Integer>();
        try (var paths = Files.list(Path.of("src/main/proto"))) {
            for (var path : paths.filter(p -> p.toString().endsWith(".proto")).toList()) {
                var match = COMMAND.matcher(Files.readString(path));
                while (match.find()) {
                    String name = match.group(2);
                    assertFalse(name.matches("[A-P]{11}"), name);
                    assertNull(expected.put(name, Integer.parseInt(match.group(1))), name);
                }
            }
        }
        return expected;
    }

    @Test
    void retainedSchemasMatchBindingsAndLoadTheirGeneratedMessage() throws Exception {
        var expected = commandsInSchemas();
        var bound = new HashMap<String, Integer>();
        var ids = new HashSet<Integer>();
        for (var field : PacketOpcodes.class.getFields()) {
            if (field.getType() != int.class || !Modifier.isStatic(field.getModifiers())) continue;
            String name = field.getName();
            int id = field.getInt(null);
            if (id <= 0) {
                assertEquals(-1, PacketOpcodesUtils.getOpcode(name), name);
                assertEquals("UNKNOWN", PacketOpcodesUtils.getOpcodeName(id), name);
                continue;
            }
            assertTrue(ids.add(id), name + " duplicated CmdId " + id);
            assertEquals(name, PacketOpcodesUtils.getOpcodeName(id));
            assertEquals(id, PacketOpcodesUtils.getOpcode(name), name);
            assertNotNull(ProtoFieldNumberOverrides.findMessageDescriptor(name), name);
            // Keep the complete CmdId/name registry for diagnostics, including packets
            // the server does not implement. Only retained schemas have generated classes.
            if (!expected.containsKey(name)) continue;
            assertTrue(MessageLite.class.isAssignableFrom(
                    PacketOpcodesUtils.loadProtocolClass(name, true)), name);
            bound.put(name, id);
        }
        assertEquals(expected, bound);
    }

    @Test
    void activePacketHandlersHaveDistinctKnownIds() {
        var handlers = new HashMap<Integer, Class<?>>();
        for (var type : Grasscutter.reflector.getSubTypesOf(PacketHandler.class)) {
            var route = type.getAnnotation(Opcodes.class);
            if (route == null || route.disabled() || route.value() <= 0) continue;
            assertNotEquals("UNKNOWN", PacketOpcodesUtils.getOpcodeName(route.value()), type.getName());
            assertNull(handlers.put(route.value(), type), type.getName());
        }
        assertTrue(handlers.containsKey(PacketOpcodes.PlayerLoginReq));
    }

    @Test
    void highCommandIdsRoundTripAsUnsignedShorts() {
        int opcode = PacketOpcodes._GetBeyondActivityInfoReq;
        assertEquals(38243, opcode);
        var frame = ByteBuffer.wrap(new BasePacket(opcode).build());
        assertEquals(opcode, Short.toUnsignedInt(frame.getShort(2)));
    }
}

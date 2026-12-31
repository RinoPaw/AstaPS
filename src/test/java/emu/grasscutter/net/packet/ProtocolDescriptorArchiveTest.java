package emu.grasscutter.net.packet;

import static org.junit.jupiter.api.Assertions.*;

import com.google.protobuf.DescriptorProtos.FileDescriptorSet;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

final class ProtocolDescriptorArchiveTest {
    @Test
    void allArchivedSchemasKeepTheirCompleteDependencyGraphs() throws Exception {
        try (var input = getClass().getResourceAsStream("/protocol/diagnostic-descriptors.pb")) {
            assertNotNull(input);
            var archive = FileDescriptorSet.parseFrom(input);
            assertEquals(6733, archive.getFileCount());
            for (var original : archive.getFileList()) {
                var resolved = ProtocolDescriptorArchive.findFile(original.getName());
                assertNotNull(resolved, original.getName());
                assertEquals(original, resolved.toProto(), original.getName());
            }
        }
        assertNull(ProtocolDescriptorArchive.findFile("NonexistentProtocol.proto"));
    }

    @Test
    void removedGeneratedClassesRemainAvailableToDescriptorQueriesAndPacketLogging()
            throws Exception {
        assertThrows(ClassNotFoundException.class,
                () -> PacketOpcodesUtils.loadProtocolClass("AbyssWarAccountRsp", true));
        var descriptor =
                ProtoFieldNumberOverrides.findMessageDescriptor("AbyssWarAccountRsp");
        assertNotNull(descriptor);
        assertEquals(10, descriptor.findFieldByName("retcode").getNumber());
        assertSame(descriptor,
                ProtoFieldNumberOverrides.findMessageDescriptor(
                        "AbyssWarAccountRsp.proto:AbyssWarAccountRsp"));
        assertNotNull(descriptor.findFieldByNumber(1).getMessageType());
        var text = DecodedPacketLogger.formatPayload(
                PacketOpcodes.AbyssWarAccountRsp, HexFormat.of().parseHex("502a"), null);
        assertTrue(text.contains("retcode: 42"), text);
    }
}

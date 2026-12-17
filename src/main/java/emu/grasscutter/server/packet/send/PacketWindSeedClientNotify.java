package emu.grasscutter.server.packet.send;

import com.google.protobuf.CodedOutputStream;
import emu.grasscutter.Grasscutter;
import emu.grasscutter.config.Configuration;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.WindSeedType1NotifyOuterClass.WindSeedType1Notify;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public class PacketWindSeedClientNotify extends BasePacket {
    public static final int CMD = PacketOpcodes.WindSeedType1Notify;
    public static final int FIELD = WindSeedType1Notify.PAYLOAD_FIELD_NUMBER;

    /** Use the flat notify binding, separate from the WindSeedClientNotify oneof. */
    static int cmdId() {
        int configured = Configuration.GAME_OPTIONS.watermark.cmdId;
        return configured > 0 ? configured : PacketOpcodes.WindSeedType1Notify;
    }

    private static final int DEFAULT_PAYLOAD_FIELD = WindSeedType1Notify.PAYLOAD_FIELD_NUMBER;

    /**
     * True when the wind seed notify is switched off entirely - the safe setting if a CmdId hangs
     * the client. Only a NEGATIVE value disables it; 0 means "use the opcode the dump gives us",
     * which is the normal setting now that the number is known.
     */
    public static boolean disabled() {
        return Configuration.GAME_OPTIONS.watermark.cmdId < 0;
    }

    /** Encodes a payload at the configured field number. Shared by the other wind seed packets. */
    public static byte[] encode(byte[] luac) {
        return encode(luac, Configuration.GAME_OPTIONS.watermark.payloadField);
    }

    static byte[] encode(byte[] luac, int field) {
        if (field <= 0) field = DEFAULT_PAYLOAD_FIELD;

        var bos = new ByteArrayOutputStream();
        var out = CodedOutputStream.newInstance(bos);
        try {
            out.writeByteArray(field, luac);
            out.flush();
        } catch (IOException e) {
            Grasscutter.getLogger().error("Failed to encode the wind seed payload.", e);
        }
        return bos.toByteArray();
    }

    public PacketWindSeedClientNotify(String givenPath) {
        super(cmdId());
        final Path path = Paths.get(givenPath, new String[0]);
        byte[] data;
        try {
            data = Files.readAllBytes(path);
        } catch (Exception e) {
            data = emu.grasscutter.utils.LuaShell.getLuaShell();
        }

        this.setData(encode(data));
    }

    public PacketWindSeedClientNotify(byte[] data) {
        super(cmdId());
        this.setData(encode(data));
    }

    /**
     * One candidate of a sweep: an explicit CmdId and payload field rather than the configured
     * pair.
     */
    public PacketWindSeedClientNotify(byte[] data, int cmdId, int payloadField) {
        super(cmdId);
        this.setData(encode(data, payloadField));
    }
}

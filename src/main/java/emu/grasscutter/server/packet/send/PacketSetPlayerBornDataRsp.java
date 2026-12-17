package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.SetPlayerBornDataRspOuterClass.SetPlayerBornDataRsp;

public class PacketSetPlayerBornDataRsp extends BasePacket {
    public static final int CMD_ID = PacketOpcodes.SetPlayerBornDataRsp;

    /** Success is encoded as an empty payload because protobuf defaults retcode to zero. */
    public PacketSetPlayerBornDataRsp() {
        super(CMD_ID);
    }

    public PacketSetPlayerBornDataRsp(int retcode) {
        this();
        if (retcode != 0) {
            this.setData(SetPlayerBornDataRsp.newBuilder().setRetcode(retcode));
        }
    }
}

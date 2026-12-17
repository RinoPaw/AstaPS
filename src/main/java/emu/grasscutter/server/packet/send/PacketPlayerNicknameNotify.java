package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.PlayerNicknameNotifyOuterClass.PlayerNicknameNotify;

public class PacketPlayerNicknameNotify extends BasePacket {
    public PacketPlayerNicknameNotify(String nickname) {
        super(PacketOpcodes.PlayerNicknameNotify);
        setData(PlayerNicknameNotify.newBuilder().setNickname(nickname));
    }
}

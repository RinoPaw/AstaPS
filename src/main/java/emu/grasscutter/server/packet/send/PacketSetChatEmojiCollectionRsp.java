package emu.grasscutter.server.packet.send;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.SetChatEmojiCollectionRspOuterClass.SetChatEmojiCollectionRsp;

public class PacketSetChatEmojiCollectionRsp extends BasePacket {
    public PacketSetChatEmojiCollectionRsp() {
        super(PacketOpcodes.SetChatEmojiCollectionRsp);
        setData(SetChatEmojiCollectionRsp.getDefaultInstance());
    }
}

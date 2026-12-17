package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.player.ProfilePictureHelper;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.SetPlayerProfileFrameRspOuterClass.SetPlayerProfileFrameRsp;

public class PacketSetPlayerProfileFrameRsp extends BasePacket {

    public PacketSetPlayerProfileFrameRsp(Player player, int retcode, int sequence) {
        super(PacketOpcodes.SetPlayerProfileFrameRsp, sequence);

        SetPlayerProfileFrameRsp proto =
                SetPlayerProfileFrameRsp.newBuilder()
                        .setRetcode(retcode)
                        .setProfilePicture(
                                ProfilePictureHelper.toProto(player.getHeadImage()).toBuilder()
                                        .setProfileFrameId(player.getProfileFrameId()))
                        .build();

        this.setData(proto);
    }
}

package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.beyond.BeyondPlayerProfiles;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.BeyondPlayerDetail._BeyondPlayerDetail;
import emu.grasscutter.net.proto.GetBeyondPlayerDetailRsp._GetBeyondPlayerDetailRsp;

public final class PacketBeyondPlayerDetailRsp extends BasePacket {
    public PacketBeyondPlayerDetailRsp(Player player) {
        this(player, 0);
    }

    public PacketBeyondPlayerDetailRsp(Player player, int clientSequence) {
        super(PacketOpcodes._GetBeyondPlayerDetailRsp, clientSequence);
        setData(_GetBeyondPlayerDetailRsp.newBuilder()
                .addBeyondPlayerDetailList(_BeyondPlayerDetail.newBuilder()
                        .setBeyondPlayerSocialInfo(BeyondPlayerProfiles.social(player))));
    }
}

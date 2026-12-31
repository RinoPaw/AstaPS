package emu.grasscutter.server.packet.recv;

import emu.grasscutter.game.activity.leylinechallenge.LeyLineChallengeCombat;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.PlayerQuitDungeonRspOuterClass.PlayerQuitDungeonRsp;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.server.game.GameSession;

@Opcodes(PacketOpcodes.PlayerQuitDungeonReq)
public class HandlerPlayerQuitDungeonReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        var player = session.getPlayer();
        var response = new BasePacket(PacketOpcodes.PlayerQuitDungeonRsp);
        switch (LeyLineChallengeCombat.quitDungeon(player)) {
            case NOT_ACTIVE -> player.getServer().getDungeonSystem().exitDungeon(player);
            case TRANSFER_FAILED -> response.setData(
                    PlayerQuitDungeonRsp.newBuilder().setRetcode(Retcode.RET_DUNGEON_QUIT_FAIL_VALUE));
            case HANDLED -> { }
        }
        player.sendPacket(response);
    }
}

package emu.grasscutter.server.packet.recv;

import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.GetShopBatchReq._GetShopBatchReq;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketGetShopBatchRsp;

@Opcodes(PacketOpcodes._GetShopBatchReq)
public class HandlerGetShopBatchReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        _GetShopBatchReq req = _GetShopBatchReq.parseFrom(payload == null ? new byte[0] : payload);
        var player = session.getPlayer();
        if (player == null) {
            session.send(new BasePacket(PacketOpcodes._GetShopBatchRsp));
            return;
        }
        PacketGetShopBatchRsp response;
        synchronized (player.getInventory()) {
            response =
                    new PacketGetShopBatchRsp(
                            player, session.getServer().getShopSystem(), req.getShopTypeListList());
        }
        session.send(response);
    }
}

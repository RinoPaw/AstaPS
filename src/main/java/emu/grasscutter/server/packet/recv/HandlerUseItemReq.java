package emu.grasscutter.server.packet.recv;

import emu.grasscutter.game.inventory.GameItem;
import emu.grasscutter.game.props.ItemUseAction.ItemUseSelectItems;
import emu.grasscutter.game.systems.ArtifactTransmuterSystem;
import emu.grasscutter.game.systems.MusicGameBookSystem;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.UseItemReqOuterClass.UseItemReq;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketUseItemRsp;

@Opcodes(PacketOpcodes.UseItemReq)
public class HandlerUseItemReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        UseItemReq req = UseItemReq.parseFrom(payload);
        GameItem item = session.getPlayer().getInventory().getItemByGuid(req.getGuid());

        // Artifact Transmuter: useOp is NONE. Ack UseItemRsp, then full offer sync (FLIJ +
        // companion).
        if (item != null && item.getItemId() == ArtifactTransmuterSystem.GADGET_ITEM_ID) {
            ArtifactTransmuterSystem.ensureGadget(session.getPlayer());
            session.send(new PacketUseItemRsp(req.getTargetGuid(), item));
            ArtifactTransmuterSystem.sendDataNotify(session.getPlayer());
            return;
        }

        // Repertoire: opens MusicGameMainPage; sync MusicGameBookAllDataNotify.
        if (item != null && item.getItemId() == MusicGameBookSystem.GADGET_ITEM_ID) {
            MusicGameBookSystem.ensureGadget(session.getPlayer());
            session.send(new PacketUseItemRsp(req.getTargetGuid(), item));
            MusicGameBookSystem.sendDataNotify(session.getPlayer());
            return;
        }

        int option = req.getOptionIdx();
        if (req.getOptionIdxListCount() > 0 && item != null && item.getItemData() != null) {
            var actions = item.getItemData().getItemUseActions();
            if (actions != null && actions.stream().anyMatch(ItemUseSelectItems.class::isInstance)) {
                // The inventory applies one choice to the entire stack. Never silently pick
                // the first entry of a multi-choice request or override a conflicting index.
                int listed = req.getOptionIdxList(0);
                if (req.getOptionIdxListCount() != 1
                        || listed <= 0
                        || (option != 0 && option != listed)) {
                    session.send(new PacketUseItemRsp());
                    return;
                }
                option = listed;
            }
        }

        GameItem useItem =
                session.getServer()
                        .getInventorySystem()
                        .useItem(
                                session.getPlayer(),
                                req.getTargetGuid(),
                                req.getGuid(),
                                req.getCount(),
                                option,
                                req.getIsEnterMpDungeonTeam());
        if (useItem != null) {
            session.send(new PacketUseItemRsp(req.getTargetGuid(), useItem));
        } else {
            session.send(new PacketUseItemRsp());
        }
    }
}

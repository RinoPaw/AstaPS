package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.shop.ShopSystem;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.GetShopBatchRsp._GetShopBatchRsp;
import java.util.LinkedHashSet;
import java.util.List;

public class PacketGetShopBatchRsp extends BasePacket {
    public PacketGetShopBatchRsp(Player player, ShopSystem manager, List<Integer> shopTypes) {
        super(PacketOpcodes._GetShopBatchRsp);

        var rsp = _GetShopBatchRsp.newBuilder();
        if (shopTypes != null && !shopTypes.isEmpty()) {
            for (int shopType : new LinkedHashSet<>(shopTypes)) {
                rsp.addShopList(PacketGetShopRsp.buildShop(player, manager, shopType));
            }
        }
        player.save();
        this.setData(rsp.build());
    }
}

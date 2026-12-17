package emu.grasscutter.game.systems;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.game.inventory.GameItem;
import emu.grasscutter.game.inventory.Inventory;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.props.ActionReason;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.MusicGameBookAllDataNotify._MusicGameBookAllDataNotify;

/** Opens Repertoire of Myriad Melodies without consuming the widget. */
public final class MusicGameBookSystem {
    /**
     * Repertoire of Myriad Melodies, adjacent to the Artifact Transmuter (220109) in the widget
     * block.
     */
    public static final int GADGET_ITEM_ID = 220110;

    private MusicGameBookSystem() {}

    /** Make sure the widget is actually in the bag before answering a use of it. */
    public static void ensureGadget(Player player) {
        if (player == null) {
            return;
        }
        Inventory inv = player.getInventory();
        if (inv == null) {
            return;
        }
        if (inv.getItemCountById(GADGET_ITEM_ID) <= 0) {
            inv.addItem(new GameItem(GADGET_ITEM_ID, 1), ActionReason.PlayerUpgradeReward);
        }
    }

    /** Push the repertoire so MusicGameMainPage has something to render. */
    public static void sendDataNotify(Player player) {
        if (player == null) {
            return;
        }
        try {
            BasePacket packet = new BasePacket(PacketOpcodes._MusicGameBookAllDataNotify);
            packet.setData(_MusicGameBookAllDataNotify.getDefaultInstance());
            player.sendPacket(packet);
        } catch (Throwable t) {
            Grasscutter.getLogger().warn("[MusicGameBook] data notify failed: {}", t.toString());
        }
    }
}

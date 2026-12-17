package emu.grasscutter.net.packet;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.systems.TestPlayers;
import emu.grasscutter.net.proto.GetPlayerBlacklistRspOuterClass.GetPlayerBlacklistRsp;
import emu.grasscutter.net.proto.SetChatEmojiCollectionRspOuterClass.SetChatEmojiCollectionRsp;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.recv.HandlerGetPlayerBlacklistReq;
import emu.grasscutter.server.packet.recv.HandlerSetChatEmojiCollectionReq;
import emu.grasscutter.server.packet.send.PacketMarkNewNotify;
import emu.grasscutter.server.packet.send.PacketShowClientGuideNotify;
import emu.grasscutter.server.packet.send.PacketUnfreezeGroupLimitNotify;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

final class Protocol73NotificationTest {
    private static byte[] hex(String value) {
        return HexFormat.of().parseHex(value);
    }

    @Test
    void playerNotificationsUseTheSevenThreeFieldNumbers() {
        var mark = new PacketMarkNewNotify(null, 3, new ArrayList<>(List.of(4, 300)));
        assertEquals(1234, mark.getOpcode());
        assertArrayEquals(hex("520304ac026803"), mark.getData());

        var guide = new PacketShowClientGuideNotify("abc");
        assertEquals(27585, guide.getOpcode());
        assertArrayEquals(hex("2a03616263"), guide.getData());

        var point = new PacketUnfreezeGroupLimitNotify(42, 3);
        assertEquals(4561, point.getOpcode());
        assertArrayEquals(hex("382a4003"), point.getData());
    }

    @Test
    void socialHandlersUseDistinctReplyIdsAndRetcodeFields() throws Exception {
        var player = new TestPlayers.TestPlayer(TestPlayers.server(), 991288);
        var sent = new ArrayList<BasePacket>();
        var session = new GameSession(null) {
            @Override
            public Player getPlayer() {
                return player;
            }

            @Override
            public void send(BasePacket packet) {
                sent.add(packet);
            }
        };
        new HandlerGetPlayerBlacklistReq().handle(session, new byte[0], new byte[0]);
        // SetChatEmojiCollectionReq field 15 contains packed emoji IDs in field 1.
        new HandlerSetChatEmojiCollectionReq().handle(session, new byte[0], hex("7a050a0304ac02"));
        assertEquals(List.of(4, 300), player.getChatEmojiIdList());
        assertEquals(2, sent.size());
        var blacklist = sent.getFirst();
        assertEquals(21305, blacklist.getOpcode());
        assertTrue(blacklist.shouldBuildHeader());
        assertEquals(GetPlayerBlacklistRsp.getDefaultInstance(),
                GetPlayerBlacklistRsp.parseFrom(blacklist.getData()));
        var emoji = sent.getLast();
        assertEquals(26655, emoji.getOpcode());
        assertEquals(0, SetChatEmojiCollectionRsp.parseFrom(emoji.getData()).getRetcode());

        // A default success reply has no fields on the wire. Exercise non-default tags too.
        var populated = GetPlayerBlacklistRsp.parseFrom(hex("42005001"));
        assertEquals(1, populated.getFriendBriefListCount());
        assertEquals(1, populated.getRetcode());
        assertEquals(1, SetChatEmojiCollectionRsp.parseFrom(hex("6001")).getRetcode());
    }
}

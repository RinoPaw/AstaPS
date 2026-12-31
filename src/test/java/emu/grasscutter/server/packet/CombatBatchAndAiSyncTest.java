package emu.grasscutter.server.packet;

import static org.junit.jupiter.api.Assertions.*;

import com.google.protobuf.ByteString;
import emu.grasscutter.game.player.InvokeHandler;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.world.Scene;
import emu.grasscutter.game.world.World;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketHandler;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.AiSyncInfoOuterClass.AiSyncInfo;
import emu.grasscutter.net.proto.CombatInvocationsNotifyOuterClass.CombatInvocationsNotify;
import emu.grasscutter.net.proto.CombatInvokeEntryOuterClass.CombatInvokeEntry;
import emu.grasscutter.net.proto.CombatTypeArgumentOuterClass.CombatTypeArgument;
import emu.grasscutter.net.proto.EntityAiSyncNotifyOuterClass.EntityAiSyncNotify;
import emu.grasscutter.net.proto.ForwardTypeOuterClass.ForwardType;
import emu.grasscutter.net.proto.UnionCmdNotifyOuterClass.UnionCmdNotify;
import emu.grasscutter.net.proto.UnionCmdOuterClass.UnionCmd;
import emu.grasscutter.server.game.GameServer;
import emu.grasscutter.server.game.GameServerPacketHandler;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.game.GameSession.SessionState;
import emu.grasscutter.server.packet.recv.HandlerCombatInvocationsNotify;
import emu.grasscutter.server.packet.recv.HandlerUnionCmdNotify;
import emu.grasscutter.server.packet.send.PacketAbilityInvocationsNotify;
import emu.grasscutter.server.packet.send.PacketCombatInvocationsNotify;
import emu.grasscutter.server.packet.send.PacketEntityAiSyncNotify;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

final class CombatBatchAndAiSyncTest {

    @Test
    @DisplayName("PacketEntityAiSyncNotify sets has_path_to_target=true for alerted monsters")
    void entityAiSyncNotifySetsHasPathToTarget() throws Exception {
        var incoming =
                EntityAiSyncNotify.newBuilder()
                        .addLocalAvatarAlertedMonsterList(33554433)
                        .addLocalAvatarAlertedMonsterList(33554434)
                        .build();

        var packet = new PacketEntityAiSyncNotify(incoming);
        assertEquals(PacketOpcodes.EntityAiSyncNotify, packet.getOpcode());

        var decoded = EntityAiSyncNotify.parseFrom(packet.getData());
        assertEquals(2, decoded.getInfoListCount());
        assertEquals(33554433, decoded.getInfoList(0).getEntityId());
        assertTrue(decoded.getInfoList(0).getHasPathToTarget());
        assertFalse(decoded.getInfoList(0).getIsSelfKilling());
        assertEquals(33554434, decoded.getInfoList(1).getEntityId());
        assertTrue(decoded.getInfoList(1).getHasPathToTarget());
        assertEquals(12, AiSyncInfo.HAS_PATH_TO_TARGET_FIELD_NUMBER);
    }

    @Test
    @DisplayName("CombatInvocationsNotify inside UnionCmdNotify coalesces into one broadcast packet")
    void combatInvocationsInsideUnionCmdBatchFlushOnce() throws Exception {
        var f = createFixture();
        var unionBuilder = UnionCmdNotify.newBuilder();

        for (int i = 0; i < 5; i++) {
            var entry =
                    CombatInvokeEntry.newBuilder()
                            .setArgumentType(
                                    CombatTypeArgument.CombatTypeArgument_COMBAT_FACE_TO_DIR)
                            .setForwardType(ForwardType.ForwardType_FORWARD_TO_ALL)
                            .setCombatData(ByteString.copyFrom(new byte[] {(byte) (i + 1)}))
                            .build();
            var combat = CombatInvocationsNotify.newBuilder().addInvokeList(entry).build();
            unionBuilder.addCmdList(
                    UnionCmd.newBuilder()
                            .setMessageId(PacketOpcodes.CombatInvocationsNotify)
                            .setBody(combat.toByteString()));
        }

        new HandlerUnionCmdNotify().handle(f.session, new byte[0], unionBuilder.build().toByteArray());

        assertEquals(1, f.scene.packets.size(), "Expected one coalesced combat broadcast per UnionCmd");
        var sent = CombatInvocationsNotify.parseFrom(f.scene.packets.get(0).getData());
        assertEquals(5, sent.getInvokeListCount());
    }

    @Test
    @DisplayName("Standalone CombatInvocationsNotify outside UnionCmd still flushes immediately")
    void standaloneCombatInvocationsFlushesImmediately() throws Exception {
        var f = createFixture();
        var entry =
                CombatInvokeEntry.newBuilder()
                        .setArgumentType(CombatTypeArgument.CombatTypeArgument_COMBAT_FACE_TO_DIR)
                        .setForwardType(ForwardType.ForwardType_FORWARD_TO_ALL)
                        .setCombatData(ByteString.copyFrom(new byte[] {7}))
                        .build();
        var combat = CombatInvocationsNotify.newBuilder().addInvokeList(entry).build();

        new HandlerCombatInvocationsNotify()
                .handle(f.session, new byte[0], combat.toByteArray());

        assertEquals(1, f.scene.packets.size());
        var sent = CombatInvocationsNotify.parseFrom(f.scene.packets.get(0).getData());
        assertEquals(1, sent.getInvokeListCount());
    }

    @Test
    @DisplayName("InvokeHandler skips FORWARD_TO_ALL_EXCEPT_CUR packet creation in single-player")
    void invokeHandlerSkipsForwardExceptCurInSinglePlayer() throws Exception {
        var f = createFixture();
        f.scene.playerCount = 1;
        var entry =
                CombatInvokeEntry.newBuilder()
                        .setArgumentType(
                                CombatTypeArgument.CombatTypeArgument_COMBAT_FACE_TO_DIR)
                        .setForwardType(ForwardType.ForwardType_FORWARD_TO_ALL_EXCEPT_CUR)
                        .setCombatData(ByteString.copyFrom(new byte[] {9}))
                        .build();
        f.player.getCombatInvokeHandler().addEntry(entry.getForwardType(), entry);
        f.player.getCombatInvokeHandler().update(f.player);

        assertEquals(0, f.scene.packets.size());
        assertEquals(0, f.scene.otherPackets.size());

        // In multiplayer, FORWARD_TO_ALL_EXCEPT_CUR is forwarded to others
        f.scene.playerCount = 2;
        f.player.getCombatInvokeHandler().addEntry(entry.getForwardType(), entry);
        f.player.getCombatInvokeHandler().update(f.player);
        assertEquals(1, f.scene.otherPackets.size());
    }

    private static Fixture createFixture() throws Exception {
        var f = new Fixture();
        f.player = allocate(TestPlayer.class);
        f.scene = allocate(TestScene.class);
        f.scene.packets = new ArrayList<>();
        f.scene.otherPackets = new ArrayList<>();
        f.scene.playerCount = 1;
        f.world = allocate(World.class);
        f.player.scene = f.scene;
        f.player.world = f.world;
        set(f.player, Player.class, "attackResults", new ArrayDeque<>());
        set(
                f.player,
                Player.class,
                "combatInvokeHandler",
                new InvokeHandler<>(PacketCombatInvocationsNotify.class));
        set(
                f.player,
                Player.class,
                "abilityInvokeHandler",
                new InvokeHandler<>(PacketAbilityInvocationsNotify.class));

        var handlers = new Int2ObjectOpenHashMap<PacketHandler>();
        handlers.put(
                PacketOpcodes.CombatInvocationsNotify, new HandlerCombatInvocationsNotify());
        var packetHandler = allocate(GameServerPacketHandler.class);
        set(packetHandler, GameServerPacketHandler.class, "handlers", handlers);

        var server = allocate(GameServer.class);
        set(server, GameServer.class, "packetHandler", packetHandler);

        f.session = allocate(GameSession.class);
        set(f.session, GameSession.class, "server", server);
        set(f.session, GameSession.class, "player", f.player);
        f.session.setState(SessionState.ACTIVE);
        return f;
    }

    private static final class Fixture {
        TestPlayer player;
        TestScene scene;
        World world;
        GameSession session;
    }

    private static final class TestPlayer extends Player {
        Scene scene;
        World world;

        @Override
        public Scene getScene() {
            return scene;
        }

        @Override
        public World getWorld() {
            return world;
        }
    }

    private static final class TestScene extends Scene {
        List<BasePacket> packets;
        List<BasePacket> otherPackets;
        int playerCount;

        TestScene() {
            super(null, null);
        }

        @Override
        public int getPlayerCount() {
            return playerCount;
        }

        @Override
        public void broadcastPacket(BasePacket packet) {
            packets.add(packet);
        }

        @Override
        public void broadcastPacketToOthers(Player excludedPlayer, BasePacket packet) {
            otherPackets.add(packet);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T allocate(Class<T> type) throws Exception {
        return (T) unsafe().allocateInstance(type);
    }

    private static void set(Object target, Class<?> owner, String fieldName, Object value)
            throws Exception {
        Field f = owner.getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static Unsafe unsafe() throws Exception {
        Field f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (Unsafe) f.get(null);
    }
}

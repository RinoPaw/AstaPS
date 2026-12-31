package emu.grasscutter.scripts;

import static emu.grasscutter.config.Configuration.SERVER;
import static org.junit.jupiter.api.Assertions.*;

import com.google.protobuf.DynamicMessage;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.config.ConfigGlobalCombat;
import emu.grasscutter.game.props.SceneType;
import emu.grasscutter.game.world.TestWorld;
import emu.grasscutter.game.world.Position;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.packet.ProtoFieldNumberOverrides;
import emu.grasscutter.net.proto.DungeonShowReminderNotifyOuterClass.DungeonShowReminderNotify;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.luaj.vm2.*;

@ExtendWith(ServerResourceFixture.class)
final class SceneRemindersTest {
    private boolean enabled;
    private ConfigGlobalCombat combat;
    private TestWorld.TestScene scene;
    private final Recipient host = new Recipient(7001);
    private final Recipient guest = new Recipient(7002);
    private ScriptLib lib;

    @BeforeEach
    void setup() throws Exception {
        combat = GameData.getConfigGlobalCombat();
        enabled = SERVER.game.enableScriptInBigWorld;
        ScriptLoader.init();
        SERVER.game.enableScriptInBigWorld = false;
        scene = new TestWorld.TestScene(TestWorld.create(host), 3, SceneType.SCENE_WORLD);
        scene.getPlayers().add(host);
        host.setScene(scene);
        guest.setScene(scene);
        lib = ScriptLoader.getScriptLib();
        lib.setSceneScriptManager(scene.getScriptManager());
    }

    @AfterEach
    void restore() {
        lib.removeSceneScriptManager();
        GameData.setConfigGlobalCombat(combat);
        SERVER.game.enableScriptInBigWorld = enabled;
    }

    private static final class Recipient extends TestWorld.TestPlayer {
        final List<BasePacket> sent = new ArrayList<>();
        final Position location = new Position();
        Recipient(int uid) { setUid(uid); }
        @Override public Position getPosition() { return location; }
        @Override public void sendPacket(BasePacket packet) { sent.add(packet); }
    }

    private int call(String name, LuaValue... arguments) {
        var receiver = ScriptLoader.getScriptLibLua();
        var function = receiver.get(name);
        assertTrue(function.isfunction(), name);
        return function.invoke(LuaValue.varargsOf(receiver, LuaValue.varargsOf(arguments))).checkint(1);
    }

    private static LuaTable list(int... values) {
        var table = new LuaTable();
        for (int i = 0; i < values.length; i++) table.set(i + 1, LuaValue.valueOf(values[i]));
        return table;
    }

    private static LuaTable center() {
        var table = new LuaTable();
        table.set("x", 0);
        table.set("y", 0);
        table.set("z", 0);
        return table;
    }

    private static Object field(BasePacket packet, String name, int number) throws Exception {
        var descriptor = ProtoFieldNumberOverrides.findMessageDescriptor(name);
        return DynamicMessage.parseFrom(descriptor, packet.getData())
                .getField(descriptor.findFieldByNumber(number));
    }

    @Test
    void radiusIncludesBoundaryAndUsesVerticalDistance() throws Exception {
        scene.getPlayers().add(guest);
        host.location.set(3, 0, 4);
        guest.location.set(0, 6, 0);
        assertEquals(0, call("ShowReminderRadius", LuaValue.valueOf(91), center(), LuaValue.valueOf(5)));
        assertEquals(1, host.sent.size());
        var packet = host.sent.getFirst();
        assertEquals(PacketOpcodes.DungeonShowReminderNotify, packet.getOpcode());
        assertEquals(91, DungeonShowReminderNotify.parseFrom(packet.getData()).getReminderId());
        assertTrue(guest.sent.isEmpty());
    }

    @Test
    void invalidCoordinatesAndDetachedScenesDoNotSend() {
        var pos = center();
        pos.set("y", LuaValue.valueOf(Double.NaN));
        assertNotEquals(0, lib.ShowReminderRadius(42, pos, 50));
        assertNotEquals(0, lib.ShowReminderRadius(42, new LuaTable(), 50));
        assertNotEquals(0, lib.ShowReminderRadius(42, center(), -1));
        lib.removeSceneScriptManager();
        assertNotEquals(0, lib.ShowReminderRadius(42, center(), 50));
        assertTrue(host.sent.isEmpty());
    }

    @Test
    void uidTargetsAreDeduplicatedAndLimitedToTheCurrentScene() {
        scene.getPlayers().add(guest);
        assertEquals(0, call("ShowReminderByUid", list(7002, 7002, 9999), LuaValue.valueOf(42)));
        assertEquals(1, guest.sent.size());
        guest.setScene(null);
        assertEquals(0, call("ShowReminderByUid", list(7002), LuaValue.valueOf(43)));
        assertEquals(1, guest.sent.size());
        assertTrue(host.sent.isEmpty());
    }

    @Test
    void emptyTutorialListMeansHostButExplicitTargetsRemainPrivate() throws Exception {
        scene.getPlayers().add(guest);
        assertEquals(0, call("ShowClientTutorial", LuaValue.valueOf(45), list()));
        assertTrue(guest.sent.isEmpty());
        assertEquals(0, call("ShowClientTutorial", LuaValue.valueOf(46), list(7002)));
        assertEquals(1, host.sent.size());
        var packet = guest.sent.getFirst();
        assertEquals(PacketOpcodes.ShowClientTutorialNotify, packet.getOpcode());
        assertEquals(46, field(packet, "ShowClientTutorialNotify", 8));
    }

    @Test
    void templatePreservesSignedValuesAndUsesSeparatePackets() throws Exception {
        scene.getPlayers().add(guest);
        assertEquals(0, call("ShowTemplateReminder", LuaValue.valueOf(51), list(-4, 0, 8)));
        var packet = guest.sent.getFirst();
        assertNotSame(host.sent.getFirst(), packet);
        assertEquals(PacketOpcodes.ShowTemplateReminderNotify, packet.getOpcode());
        assertEquals(51, field(packet, "ShowTemplateReminderNotify", 3));
        assertEquals(List.of(-4, 0, 8), field(packet, "ShowTemplateReminderNotify", 12));
    }

    @Test
    void templateActorsAreNotRecipients() throws Exception {
        scene.getPlayers().add(guest);
        var options = new LuaTable();
        options.set("uid_vec", list(7002));
        options.set("param_uid_vec", list(7001));
        options.set("param_vec", list(11, 33));
        options.set("is_need_cache", LuaValue.TRUE);
        assertEquals(0, call("AssignPlayerShowTemplateReminder", LuaValue.valueOf(52), options));
        var packet = guest.sent.getFirst();
        assertEquals(List.of(7001), field(packet, "ShowTemplateReminderNotify", 15));
        assertEquals(List.of(11, 33), field(packet, "ShowTemplateReminderNotify", 12));
        assertEquals(true, field(packet, "ShowTemplateReminderNotify", 7));
        assertTrue(host.sent.isEmpty());
    }

    @Test
    void revokeRespectsDirectAndNamedListsAndAnExplicitBroadcast() throws Exception {
        scene.getPlayers().add(guest);
        var named = new LuaTable();
        named.set("uid_vec", list(7002));
        assertEquals(0, lib.RevokePlayerShowTemplateReminder(53, named));
        assertEquals(0, lib.RevokePlayerShowTemplateReminder(53, list(7002)));
        assertTrue(host.sent.isEmpty());
        assertEquals(2, guest.sent.size());
        assertEquals(0, lib.RevokePlayerShowTemplateReminder(53, list()));
        assertEquals(3, guest.sent.size());
        assertEquals(true, field(host.sent.getFirst(), "ShowTemplateReminderNotify", 13));
    }

    @Test
    void malformedRecipientsCannotTurnIntoBroadcastsOrPartialSends() {
        var ids = list(7001);
        ids.set(3, LuaValue.valueOf(7002));
        assertNotEquals(0, lib.RevokePlayerShowTemplateReminder(53, ids));
        ids.set(2, LuaValue.valueOf(7001.5));
        assertNotEquals(0, lib.RevokePlayerShowTemplateReminder(53, ids));
        assertNotEquals(0, lib.AssignPlayerShowTemplateReminder(53, new LuaTable()));
        assertTrue(host.sent.isEmpty());
    }

    @Test
    void fractionalRadiusIsNotRoundedDownByTheLuaBinding() {
        host.location.set(0, 1.25f, 0);
        assertEquals(0, call("ShowReminderRadius", LuaValue.valueOf(21), center(), LuaValue.valueOf(1.5)));
        assertEquals(1, host.sent.size());
    }

    @Test
    void invalidRadiusCannotBeCoercedToZeroOrAnUnboundedBroadcast() {
        for (double invalid : new double[] {-0.5, Double.POSITIVE_INFINITY, Double.NaN}) {
            assertNotEquals(0, call("ShowReminderRadius", LuaValue.valueOf(21), center(),
                    LuaValue.valueOf(invalid)));
        }
        assertTrue(host.sent.isEmpty());
    }

    @Test
    void mixedRecipientFormatsCannotOverrideAnExplicitList() {
        var mixed = list(7002);
        mixed.set("uid_vec", list(7001));
        assertNotEquals(0, lib.RevokePlayerShowTemplateReminder(54, mixed));
        assertTrue(host.sent.isEmpty());
    }
}

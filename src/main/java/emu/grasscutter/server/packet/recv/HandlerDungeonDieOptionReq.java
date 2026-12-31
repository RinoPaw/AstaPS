package emu.grasscutter.server.packet.recv;

import emu.grasscutter.game.props.SceneType;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.DungeonDieOptionReqOuterClass.DungeonDieOptionReq;
import emu.grasscutter.net.proto.PlayerDieOptionOuterClass.PlayerDieOption;
import emu.grasscutter.net.proto.RetcodeOuterClass.Retcode;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.PacketDungeonDieOptionRsp;

@Opcodes(PacketOpcodes.DungeonDieOptionReq)
public class HandlerDungeonDieOptionReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        DungeonDieOptionReq req = DungeonDieOptionReq.parseFrom(payload);
        var player = session.getPlayer();
        var scene = player.getScene();
        var dungeonManager = scene != null ? scene.getDungeonManager() : null;
        var dungeonSystem = player.getServer().getDungeonSystem();
        var dieOption = req.getDieOption();
        int remaining =
                dungeonManager != null ? dungeonManager.getRemainingReviveCount(player.getUid()) : 0;

        if (req.getIsQuitImmediately()
                || dieOption == PlayerDieOption.PlayerDieOption_DIE_OPT_CANCEL) {
            dungeonSystem.exitDungeon(player);
            player.sendPacket(
                    new PacketDungeonDieOptionRsp(
                            Retcode.RET_SUCC,
                            PlayerDieOption.PlayerDieOption_DIE_OPT_CANCEL,
                            remaining));
            return;
        }

        if (scene == null
                || scene.getSceneType() != SceneType.SCENE_DUNGEON
                || dungeonManager == null) {
            player.sendPacket(
                    new PacketDungeonDieOptionRsp(Retcode.RET_FAIL, dieOption, remaining));
            return;
        }

        switch (dieOption) {
            case PlayerDieOption_DIE_OPT_REVIVE -> {
                if (!dungeonManager.tryConsumeRevive(player.getUid())) {
                    player.sendPacket(
                            new PacketDungeonDieOptionRsp(
                                    Retcode.RET_DUNGEON_REVIVE_EXCEED_MAX_COUNT, dieOption, 0));
                    return;
                }
                int remainingAfter = dungeonManager.getRemainingReviveCount(player.getUid());
                player.sendPacket(
                        new PacketDungeonDieOptionRsp(Retcode.RET_SUCC, dieOption, remainingAfter));
                player.getTeamManager().reviveDeadAvatars(0.4f);
                scene.respawnPlayer(player, false);
            }
            case PlayerDieOption_DIE_OPT_REPLAY -> {
                player.getTeamManager().reviveDeadAvatars(1.0f);
                boolean restarted = dungeonSystem.restartDungeon(player);
                player.sendPacket(
                        new PacketDungeonDieOptionRsp(
                                restarted ? Retcode.RET_SUCC : Retcode.RET_FAIL,
                                dieOption,
                                restarted ? dungeonManager.getReviveMaxCount() : remaining));
            }
            default ->
                    player.sendPacket(
                            new PacketDungeonDieOptionRsp(Retcode.RET_SUCC, dieOption, remaining));
        }
    }
}

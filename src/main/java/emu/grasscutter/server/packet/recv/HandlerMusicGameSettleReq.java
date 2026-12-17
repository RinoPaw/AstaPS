package emu.grasscutter.server.packet.recv;

import emu.grasscutter.game.activity.musicgame.*;
import emu.grasscutter.game.props.*;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.net.proto.MusicGameBookSettleReq._MusicGameBookSettleReq;
import emu.grasscutter.net.proto.RetcodeOuterClass;
import emu.grasscutter.server.game.GameSession;
import emu.grasscutter.server.packet.send.*;
import lombok.val;

@Opcodes(PacketOpcodes._MusicGameBookSettleReq)
public class HandlerMusicGameSettleReq extends PacketHandler {

    @Override
    public void handle(GameSession session, byte[] header, byte[] payload) throws Exception {
        val req = _MusicGameBookSettleReq.parseFrom(payload);

        val activityManager = session.getPlayer().getActivityManager();

        val playerDataOpt =
                activityManager.getPlayerActivityDataByActivityType(
                        ActivityType.NEW_ACTIVITY_MUSIC_GAME);
        if (playerDataOpt.isEmpty()) {
            session.send(
                    new PacketMusicGameSettleRsp(
                            RetcodeOuterClass.Retcode.RET_MUSIC_GAME_LEVEL_CONFIG_NOT_FOUND, req));
            return;
        }

        val playerData = playerDataOpt.get();
        val handler = (MusicGameActivityHandler) playerData.getActivityHandler();
        boolean isNewRecord = false;

        // check if custom beatmap
        if (req.getUgcGuid() == 0) {
            session.getPlayer()
                    .getActivityManager()
                    .triggerWatcher(
                            WatcherTriggerType.TRIGGER_FLEUR_FAIR_MUSIC_GAME_REACH_SCORE,
                            String.valueOf(req.getBeatmapId()),
                            String.valueOf(req.getScore()));

            isNewRecord =
                    handler.setMusicGameRecord(
                            playerData,
                            MusicGamePlayerData.MusicGameRecord.of()
                                    .musicId(req.getBeatmapId())
                                    .maxCombo(req.getMaxCombo())
                                    .maxScore(req.getScore())
                                    .build());

            // update activity info
            session.send(
                    new PacketActivityInfoNotify(
                            handler.toProto(playerData, activityManager.getConditionExecutor())));
        } else {
            handler.setMusicGameCustomBeatmapRecord(
                    playerData,
                    MusicGamePlayerData.CustomBeatmapRecord.of()
                            .musicShareId(req.getUgcGuid())
                            .score(req.getScore())
                            .settle(req.getIsFinished())
                            .build());
        }

        session.send(
                new PacketMusicGameSettleRsp(req.getBeatmapId(), req.getUgcGuid(), isNewRecord));
    }
}

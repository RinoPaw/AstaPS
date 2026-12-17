package emu.grasscutter.game.activity.leylinechallenge;

import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.LeyLineChallengeAvatarRecordOuterClass.LeyLineChallengeAvatarRecord;
import emu.grasscutter.net.proto.LeyLineChallengeAvatarRecordSourceOuterClass.LeyLineChallengeAvatarRecordSource;
import emu.grasscutter.net.proto.LeyLineChallengePlayerOuterClass.LeyLineChallengePlayer;
import emu.grasscutter.net.proto.LeyLineChallengeRecordOuterClass.LeyLineChallengeRecord;
import emu.grasscutter.net.proto.LeyLineChallengeRecordTeamOuterClass.LeyLineChallengeRecordTeam;
import emu.grasscutter.net.proto.LeyLineChallengeSettleNotifyOuterClass.LeyLineChallengeSettleNotify;
import emu.grasscutter.net.proto.LeyLineChallengeStageOuterClass.LeyLineChallengeStage;
import emu.grasscutter.net.proto.LeyLineChallengeStageNotifyOuterClass.LeyLineChallengeStageNotify;
import emu.grasscutter.net.proto.SceneGalleryInfoOuterClass.SceneGalleryInfo;
import emu.grasscutter.net.proto.SocialShowAvatarInfoOuterClass.SocialShowAvatarInfo;
import java.util.List;

public final class StygianNativeState {
    private StygianNativeState() {}

    public record RoundRecord(
            int costTime, boolean finished, int roundIndex, int uid, List<Integer> avatarIds) {}

    private static LeyLineChallengeRecord.Builder encodeRecord(RoundRecord rec) {
        var record =
                LeyLineChallengeRecord.newBuilder()
                        .setIsFinished(rec.finished())
                        .setCostTime(rec.costTime())
                        .setRoundId(rec.roundIndex());
        if (rec.uid() != 0 || (rec.avatarIds() != null && !rec.avatarIds().isEmpty())) {
            var team = LeyLineChallengeRecordTeam.newBuilder().setUid(rec.uid());
            if (rec.avatarIds() != null) {
                for (int avatarId : rec.avatarIds()) {
                    team.addAvatarInfoList(SocialShowAvatarInfo.newBuilder().setAvatarId(avatarId));
                }
            }
            record.addTeamInfoList(team);
        }
        return record;
    }

    public static BasePacket packet(
            String transaction,
            int owner,
            int difficulty,
            int round,
            boolean battle,
            long stageBeginMillis,
            SceneGalleryInfo galleryInfo,
            List<Player> players,
            List<RoundRecord> records) {
        var state =
                LeyLineChallengeStageNotify.newBuilder()
                        .setStageBeginTime(stageBeginMillis)
                        .setStage(battle
                                ? LeyLineChallengeStage.LeyLineChallengeStage_BATTLE
                                : LeyLineChallengeStage.LeyLineChallengeStage_PREPARE)
                        .setDifficulty(difficulty)
                        .setOwnerUid(owner)
                        .setCurRoundNum(round);
        if (transaction != null) state.setTransaction(transaction);
        if (galleryInfo != null) state.setGalleryInfo(galleryInfo);
        if (records != null) {
            for (var rec : records) state.addRecordList(encodeRecord(rec));
        }
        if (players != null) {
            for (var player : players) {
                var info = LeyLineChallengePlayer.newBuilder().setUid(player.getUid());
                if (player.getNickname() != null) info.setNickname(player.getNickname());
                state.addPlayerList(info);
            }
        }
        return StygianProtocol.packet(PacketOpcodes.LeyLineChallengeStageNotify, state);
    }

    public static BasePacket settle(
            int difficulty,
            int round,
            boolean isSucc,
            boolean isNewRecord,
            RoundRecord currentRecord,
            List<RoundRecord> allRecords,
            List<Integer> avatarIds) {
        var result =
                LeyLineChallengeSettleNotify.newBuilder()
                        .setDifficulty(difficulty)
                        .setCurRoundNum(round)
                        .setIsNewRecord(isNewRecord)
                        .setIsSucc(isSucc);
        if (currentRecord != null) result.setCurrentRecord(encodeRecord(currentRecord));
        if (avatarIds != null) {
            for (int avatarId : avatarIds) {
                result.addAvatarRecordList(
                        LeyLineChallengeAvatarRecord.newBuilder()
                                .setSource(LeyLineChallengeAvatarRecordSource
                                        .LeyLineChallengeAvatarRecordSource_MAX_DIFFICULTY)
                                .setAvatarId(avatarId));
            }
        }
        if (allRecords != null) {
            for (var rec : allRecords) result.addRecordList(encodeRecord(rec));
        }
        return StygianProtocol.packet(PacketOpcodes.LeyLineChallengeSettleNotify, result);
    }
}

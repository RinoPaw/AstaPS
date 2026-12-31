package emu.grasscutter.game.activity.leylinechallenge;

import emu.grasscutter.game.activity.ActivityHandler;
import emu.grasscutter.game.activity.GameActivity;
import emu.grasscutter.game.activity.PlayerActivityData;
import emu.grasscutter.game.props.ActivityType;
import emu.grasscutter.net.proto.ActivityInfoOuterClass.ActivityInfo;
import emu.grasscutter.net.proto.LeyLineChallengeScheduleRecordOuterClass.LeyLineChallengeScheduleRecord;
import emu.grasscutter.net.proto.LeyLineChallengeDataOuterClass;
import emu.grasscutter.net.proto.LeyLineChallengeDifficultyInfoOuterClass.LeyLineChallengeDifficultyInfo;
import emu.grasscutter.net.proto.LeyLineChallengeAvatarSnapshotsOuterClass.LeyLineChallengeAvatarSnapshots;
import emu.grasscutter.net.proto.LeyLineChallengeDetailInfo._LeyLineChallengeDetailInfo;

@GameActivity(ActivityType.NEW_ACTIVITY_LEY_LINE_CHALLENGE)
public class LeyLineChallengeActivityHandler extends ActivityHandler {
    private static final int FIRST_WATCHER = 1526901;
    private static final int LAST_WATCHER = 1526906;

    @Override
    public void onInitPlayerActivityData(PlayerActivityData playerActivityData) {
        // Watcher progress is the activity's persistent state.
    }

    public static LeyLineChallengeDataOuterClass.LeyLineChallengeData buildSummaryState(
            LeyLineChallengeData.Schedule schedule, boolean active) {
        int scheduleId = schedule == null ? 0 : schedule.id();
        var state =
                LeyLineChallengeDataOuterClass.LeyLineChallengeData.newBuilder()
                        .setIsShowRecord(active)
                        .setActivityScheduleId(scheduleId);
        if (schedule != null) {
            state.setAvatarSnapshots(LeyLineChallengeAvatarSnapshots.newBuilder().setScheduleId(scheduleId));
        }
        return state.build();
    }

    @Override
    public void onProtoBuild(
            PlayerActivityData playerActivityData, ActivityInfo.Builder activityInfo) {
        var schedule = LeyLineChallengeData.currentSchedule();
        int scheduleId = schedule == null ? 0 : schedule.id();
        long now = System.currentTimeMillis() / 1000;
        boolean active = LeyLineChallengeData.isScheduleActive(schedule);

        // Activity id (5269) and native activity type (5701) are distinct identifiers.
        activityInfo.setActivityType(ActivityType.NEW_ACTIVITY_LEY_LINE_CHALLENGE.getValue());
        activityInfo.setIsStarting(active);
        activityInfo.setIsFinished(false);
        if (active && schedule != null) {
            activityInfo.setScheduleId(scheduleId);
            if (activityInfo.getEndTime() <= now) {
                activityInfo.setBeginTime((int) schedule.begin());
                activityInfo.setFirstDayStartTime((int) schedule.begin());
                activityInfo.setEndTime((int) schedule.end());
            }
        }

        var detail = _LeyLineChallengeDetailInfo.newBuilder();
        detail.setData(buildSummaryState(schedule, active));
        detail.setIsActive(active);

        if (active) {
            for (int difficulty = 1; difficulty <= schedule.levelIds().size(); difficulty++) {
                detail.addDifficultyInfoList(LeyLineChallengeDifficultyInfo.newBuilder().setDifficulty(difficulty));
            }
            detail.setMPDLBANDCPD(
                    LeyLineChallengeScheduleRecord.newBuilder()
                            .setScheduleId(scheduleId)
                            .setTimestamp(now)
                            .build());
            detail.setEndTime(schedule.end());
        }

        if (playerActivityData != null) {
            for (var watcher : playerActivityData.getAllWatcherInfoList()) {
                int difficulty = watcher.getWatcherId() - FIRST_WATCHER + 1;
                if (watcher.getWatcherId() < FIRST_WATCHER
                        || watcher.getWatcherId() > LAST_WATCHER
                        || watcher.getCurProgress() <= 0) continue;
                detail.addLeyLineChallengeScheduleRecordList(
                        LeyLineChallengeScheduleRecord.newBuilder()
                                .setDifficulty(difficulty)
                                .setScheduleId(scheduleId)
                                .setTimestamp(now));
            }
        }

        activityInfo.setLeyLineChallengeDetailInfo(detail);
    }
}

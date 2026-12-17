package emu.grasscutter.game.activity.leylinechallenge;

import com.google.protobuf.MessageLite;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.LeyLineChallengeDataOuterClass;
import emu.grasscutter.net.proto.LeyLineChallengeEnterRspOuterClass.LeyLineChallengeEnterRsp;
import emu.grasscutter.net.proto.LeyLineChallengeGetDataRspOuterClass.LeyLineChallengeGetDataRsp;
import emu.grasscutter.net.proto.LeyLineChallengeRetryRspOuterClass.LeyLineChallengeRetryRsp;
import emu.grasscutter.net.proto.LeyLineChallengeSetRoundTeamRspOuterClass.LeyLineChallengeSetRoundTeamRsp;
import emu.grasscutter.net.proto.LeyLineChallengeSetTeamRspOuterClass.LeyLineChallengeSetTeamRsp;
import emu.grasscutter.net.proto.LeyLineChallengeStartRspOuterClass.LeyLineChallengeStartRsp;
import emu.grasscutter.net.proto.LeyLineChallengeTeamOuterClass.LeyLineChallengeTeam;
import emu.grasscutter.net.proto.LeyLineChallengeTerminateRspOuterClass.LeyLineChallengeTerminateRsp;
import emu.grasscutter.net.proto.MatchTypeOuterClass.MatchType;
import emu.grasscutter.net.proto.PlayerCancelMatchRspOuterClass.PlayerCancelMatchRsp;
import emu.grasscutter.net.proto.PlayerConfirmMatchRspOuterClass.PlayerConfirmMatchRsp;
import emu.grasscutter.net.proto.PlayerGuestConfirmMatchRspOuterClass.PlayerGuestConfirmMatchRsp;
import emu.grasscutter.net.proto.PlayerMatchAgreedResultNotifyOuterClass.PlayerMatchAgreedResultNotify;
import emu.grasscutter.net.proto.PlayerMatchInfoNotifyOuterClass.PlayerMatchInfoNotify;
import emu.grasscutter.net.proto.PlayerMatchStopNotifyOuterClass.PlayerMatchStopNotify;
import emu.grasscutter.net.proto.PlayerMatchSuccNotifyOuterClass.PlayerMatchSuccNotify;
import emu.grasscutter.net.proto.PlayerStartMatchRspOuterClass.PlayerStartMatchRsp;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Stygian team validation and packet construction using the generated protocol. */
public final class StygianProtocol {
    private StygianProtocol() {}

    static BasePacket packet(int opcode, MessageLite.Builder body) {
        var packet = new BasePacket(opcode);
        packet.setData(body);
        return packet;
    }

    static List<Integer> parseTeam(LeyLineChallengeTeam team) throws IOException {
        if (team.getAvatarListCount() > 4) throw new IOException("Too many avatars");
        var avatars = new ArrayList<Integer>();
        for (var avatar : team.getAvatarListList()) {
            if (avatar.getIsTrialAvatar() || avatar.getAvatarId() <= 0) {
                throw new IOException("Invalid avatar selection");
            }
            avatars.add(avatar.getAvatarId());
        }
        if (new HashSet<>(avatars).size() != avatars.size()) {
            throw new IOException("Duplicate avatar in team");
        }
        return List.copyOf(avatars);
    }

    /** Up to three slots. Empty slots are permitted during editing. */
    public static List<List<Integer>> parseTeamList(List<LeyLineChallengeTeam> entries)
            throws IOException {
        if (entries.size() > 3) throw new IOException("Too many teams");
        var teams = new ArrayList<List<Integer>>();
        for (var team : entries) teams.add(parseTeam(team));
        return List.copyOf(teams);
    }

    public static BasePacket enterRsp(int retcode) {
        return packet(
                PacketOpcodes.LeyLineChallengeEnterRsp,
                LeyLineChallengeEnterRsp.newBuilder().setRetcode(retcode));
    }

    public static BasePacket setTeamRsp(int retcode) {
        return packet(
                PacketOpcodes.LeyLineChallengeSetTeamRsp,
                LeyLineChallengeSetTeamRsp.newBuilder().setRetcode(retcode));
    }

    public static BasePacket setRoundTeamRsp(int retcode) {
        return packet(
                PacketOpcodes.LeyLineChallengeSetRoundTeamRsp,
                LeyLineChallengeSetRoundTeamRsp.newBuilder().setRetcode(retcode));
    }

    public static BasePacket startRsp(int retcode) {
        return packet(
                PacketOpcodes.LeyLineChallengeStartRsp,
                LeyLineChallengeStartRsp.newBuilder().setRetcode(retcode));
    }

    public static BasePacket retryRsp(int retcode) {
        return packet(
                PacketOpcodes.LeyLineChallengeRetryRsp,
                LeyLineChallengeRetryRsp.newBuilder().setRetcode(retcode));
    }

    public static BasePacket terminateRsp(int retcode) {
        return packet(
                PacketOpcodes.LeyLineChallengeTerminateRsp,
                LeyLineChallengeTerminateRsp.newBuilder().setRetcode(retcode));
    }

    public static BasePacket getDataRsp(
            int retcode, LeyLineChallengeDataOuterClass.LeyLineChallengeData data) {
        var reply = LeyLineChallengeGetDataRsp.newBuilder().setRetcode(retcode);
        if (data != null) reply.setData(data);
        return packet(PacketOpcodes.LeyLineChallengeGetDataRsp, reply);
    }

    public static BasePacket startMatch(int type, int dungeon, int code) {
        return packet(
                PacketOpcodes.PlayerStartMatchRsp,
                PlayerStartMatchRsp.newBuilder()
                        .setRetcode(code)
                        .setMatchTypeValue(type)
                        .setDungeonId(dungeon));
    }

    public static BasePacket matchInfo(int dungeon, int host, int now) {
        return packet(
                PacketOpcodes.PlayerMatchInfoNotify,
                PlayerMatchInfoNotify.newBuilder()
                        .setMatchType(MatchType.MatchType_DUNGEON)
                        .setEstimateMatchCostTime(60)
                        .setMatchBeginTime(now)
                        .setHostUid(host)
                        .setDungeonId(dungeon));
    }

    public static BasePacket matchSuccess(int dungeon, int host, int end) {
        return packet(
                PacketOpcodes.PlayerMatchSuccNotify,
                PlayerMatchSuccNotify.newBuilder()
                        .setDungeonId(dungeon)
                        .setMatchType(MatchType.MatchType_DUNGEON)
                        .setConfirmEndTime(end)
                        .setHostUid(host));
    }

    public static BasePacket matchStop(int host, int reason) {
        return packet(
                PacketOpcodes.PlayerMatchStopNotify,
                PlayerMatchStopNotify.newBuilder()
                        .setHostUid(host)
                        .setReasonValue(reason)
                        .setMatchType(MatchType.MatchType_DUNGEON));
    }

    public static BasePacket cancelMatch(int type, int code) {
        return packet(
                PacketOpcodes.PlayerCancelMatchRsp,
                PlayerCancelMatchRsp.newBuilder().setRetcode(code).setMatchTypeValue(type));
    }

    public static BasePacket confirmMatch(int type, boolean agree, boolean guest, int code) {
        if (guest) {
            return packet(
                    PacketOpcodes.PlayerGuestConfirmMatchRsp,
                    PlayerGuestConfirmMatchRsp.newBuilder()
                            .setIsAgreed(agree)
                            .setRetcode(code)
                            .setMatchTypeValue(type));
        }
        return packet(
                PacketOpcodes.PlayerConfirmMatchRsp,
                PlayerConfirmMatchRsp.newBuilder()
                        .setMatchTypeValue(type)
                        .setRetcode(code)
                        .setIsAgreed(agree));
    }

    public static BasePacket matchAgreedResult(int targetUid, int matchType, int reason) {
        return packet(
                PacketOpcodes.PlayerMatchAgreedResultNotify,
                PlayerMatchAgreedResultNotify.newBuilder()
                        .setTargetUid(targetUid)
                        .setMatchTypeValue(matchType)
                        .setReasonValue(reason));
    }
}

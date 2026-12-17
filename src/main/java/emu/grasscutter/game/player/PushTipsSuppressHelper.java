package emu.grasscutter.game.player;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.net.packet.BasePacket;
import emu.grasscutter.net.packet.PacketOpcodes;
import emu.grasscutter.net.proto.PushTipsAllDataNotifyOuterClass.PushTipsAllDataNotify;
import emu.grasscutter.net.proto.PushTipsDataOuterClass.PushTipsData;
import emu.grasscutter.server.game.GameServer;
import java.util.List;

/**
 * Marks push tips as already finished so the feature-unlock toast does not cover a widget UI the
 * moment it opens.
 */
public final class PushTipsSuppressHelper {
    /** {@code PUSH_TIPS_STATE_FINISH} - the tip is read and its reward claimed. */
    private static final int STATE_FINISH = 3;

    /** Relic define / Artifact Transmuter unlock tip. */
    private static final int TIP_RELIC_DEFINE = 7013;

    /**
     * Tips that a widget page can surface. Kept deliberately narrow: blanket-finishing every tip
     * would also silence unrelated unlocks the player has genuinely not seen.
     */
    private static final List<Integer> WIDGET_TIPS = List.of(TIP_RELIC_DEFINE);

    /**
     * The login flow sends its own push-tip state after this runs, so one suppress at login time is
     * raced and lost. Re-send a few ticks later, once that state has landed.
     */
    private static final int LOGIN_SUPPRESS_DELAY_TICKS = 10;

    private PushTipsSuppressHelper() {}

    /** Finish every tip a widget page can raise. */
    public static void suppressAll(Player player) {
        suppress(player, WIDGET_TIPS);
    }

    /** Finish the relic-define tip on its own, ahead of an Offer data notify. */
    public static void suppressRelicDefine(Player player) {
        suppress(player, List.of(TIP_RELIC_DEFINE));
    }

    /** Re-run {@link #suppressAll} after the login push-tip state has been sent. */
    public static void scheduleLoginSuppress(Player player) {
        if (player == null) {
            return;
        }
        GameServer server = player.getSession() != null ? player.getSession().getServer() : null;
        if (server == null || server.getScheduler() == null) {
            return;
        }
        server.getScheduler()
                .scheduleDelayedTask(() -> suppressAll(player), LOGIN_SUPPRESS_DELAY_TICKS);
    }

    public static void suppress(Player player, List<Integer> tipIds) {
        if (player == null || tipIds == null || tipIds.isEmpty()) {
            return;
        }
        try {
            var notify = PushTipsAllDataNotify.newBuilder();
            for (int tipId : tipIds) {
                notify.addPushTipsList(
                        PushTipsData.newBuilder().setPushTipsId(tipId).setState(STATE_FINISH));
            }
            BasePacket packet = new BasePacket(PacketOpcodes.PushTipsAllDataNotify);
            packet.setData(notify);
            player.sendPacket(packet);
        } catch (Throwable t) {
            Grasscutter.getLogger().warn("[PushTips] suppress failed: {}", t.toString());
        }
    }
}

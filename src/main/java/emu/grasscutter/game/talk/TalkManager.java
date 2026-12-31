package emu.grasscutter.game.talk;

import static emu.grasscutter.game.quest.enums.QuestCond.QUEST_COND_COMPLETE_TALK;
import static emu.grasscutter.game.quest.enums.QuestContent.*;

import emu.grasscutter.data.GameData;
import emu.grasscutter.data.binout.MainQuestData.TalkData;
import emu.grasscutter.data.excels.TalkConfigData;
import emu.grasscutter.game.entity.EntityNPC;
import emu.grasscutter.game.entity.GameEntity;
import emu.grasscutter.game.player.*;
import emu.grasscutter.server.event.player.PlayerNpcTalkEvent;
import lombok.NonNull;

public final class TalkManager extends BasePlayerManager {
    private final java.util.concurrent.ConcurrentMap<Integer, java.util.concurrent.CompletableFuture<Boolean>>
            inProgress = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.function.Predicate<PlayerNpcTalkEvent> admission;
    private final java.util.function.BiConsumer<TalkConfigData, TalkConfigData.TalkExecParam> finishExec;
    private final java.util.function.BiConsumer<emu.grasscutter.game.quest.enums.QuestTrigger, Integer> progress;

    public TalkManager(@NonNull Player player) {
        this(player, PlayerNpcTalkEvent::call,
                (data, e) -> player.getServer().getTalkSystem().triggerExec(player, data, e),
                (trigger, id) -> {
                    var qm = player.getQuestManager();
                    if (trigger instanceof emu.grasscutter.game.quest.enums.QuestContent content) qm.queueEvent(content, id);
                    else qm.queueEvent((emu.grasscutter.game.quest.enums.QuestCond) trigger, id);
                });
    }

    TalkManager(Player player, java.util.function.Predicate<PlayerNpcTalkEvent> admission,
            java.util.function.BiConsumer<TalkConfigData, TalkConfigData.TalkExecParam> exec,
            java.util.function.BiConsumer<emu.grasscutter.game.quest.enums.QuestTrigger, Integer> progress) {
        super(player);
        this.admission = admission;
        this.finishExec = exec;
        this.progress = progress;
    }

    public interface PreparedTalk extends Runnable, AutoCloseable {
        @Override default void close() {}
    }

    public void triggerTalkAction(int talkId, int npcEntityId) {
        var talk = prepare(talkId, npcEntityId, false);
        if (talk != null) try (talk) { talk.run(); }
    }

    /** Reserve per talk/owner before plugin admission. Client packets cannot race a pending skip. */
    public PreparedTalk prepareQuestSkipTalk(int talkId) {
        return prepare(talkId, 0, true);
    }

    private PreparedTalk prepare(int talkId, int entityId, boolean skip) {
        var player = getPlayer();
        var data = GameData.getTalkConfigDataMap().get(talkId);
        int ownerId = data == null ? 0 : data.getQuestId();
        var result = new java.util.concurrent.CompletableFuture<Boolean>();
        var earlier = inProgress.putIfAbsent(talkId, result);
        if (earlier != null) {
            if (!skip) return null; // Same player, same talk already in progress.
            try {
                return earlier.get(5, java.util.concurrent.TimeUnit.SECONDS) ? () -> {} : null;
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt(); return null;
            } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException failed) {
                return null;
            }
        }
        boolean reserved = false;
        try {
            var main = ownerId <= 0 ? null : player.getQuestManager().getMainQuestById(ownerId);
            if (skip && main != null && main.getTalks().containsKey(talkId)) {
                result.complete(true); return () -> {};
            }
            if (!admission.test(new PlayerNpcTalkEvent(player, data, talkId, entityId))) return null;
            if (!skip && data != null && !isTalkNpc(data, player.getScene().getEntityById(entityId))) return null;
            var prepared = new PreparedTalk() {
                boolean used;
                public void run() {
                    if (used) return;
                    used = true;
                    if (data != null && data.getFinishExec() != null)
                        data.getFinishExec().forEach(e -> finishExec.accept(data, e));
                    if (ownerId > 0) saveTalkToQuest(talkId, ownerId);
                    progress.accept(QUEST_CONTENT_COMPLETE_ANY_TALK, talkId);
                    progress.accept(QUEST_CONTENT_COMPLETE_TALK, talkId);
                    progress.accept(QUEST_COND_COMPLETE_TALK, talkId);
                    result.complete(true);
                }
                public void close() { result.complete(false); inProgress.remove(talkId, result); }
            };
            reserved = true;
            return prepared;
        } finally {
            if (!reserved) { result.complete(false); inProgress.remove(talkId, result); }
        }
    }

    static boolean isTalkNpc(TalkConfigData talkData, GameEntity entity) {
        if (entity == null || talkData.getNpcId() == null || talkData.getNpcId().isEmpty())
            return true;
        return entity instanceof EntityNPC
                && talkData.getNpcId().contains(entity.getEntityTypeId());
    }

    public void saveTalkToQuest(int talkId, int mainQuestId) {
        // TODO, problem with this is that some talks for activity also have
        // quest id, which isn't present in QuestExcels
        var mainQuest = this.getPlayer().getQuestManager().getMainQuestById(mainQuestId);
        if (mainQuest == null) return;

        mainQuest.getTalks().put(talkId, new TalkData(talkId, ""));
        mainQuest.save();
        if (mainQuestId == 311 && (talkId == 30902 || talkId == 30904)) {
            // 丽莎对话完成后立即重查锁区门槛。
            this.getPlayer().getProgressManager().tryUnlockOpenStates();
        }
    }
}

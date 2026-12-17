package emu.grasscutter.game.systems;

import emu.grasscutter.data.GameData;
import emu.grasscutter.data.excels.reliquary.ReliquaryAffixData;
import emu.grasscutter.game.inventory.GameItem;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.props.FightProperty;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Reforge rolls shared by the typed GetReliquaryDust and GetReliquaryDustSelect handlers. */
public final class ReliquaryDustSystem {
    private ReliquaryDustSystem() {}

    public static void sendDataNotify(Player player) {
        new ReliquarySystem(player, 0).sendReforgeState();
    }

    /**
     * Rebuild append list: keep 4 base lines (one each type), redistribute upgrade rolls with
     * guarantee on chosen types.
     */
    // 保留四种副属性和强化次数，按权重重抽到满足本次保底。
    static List<Integer> reshuffleNative(GameItem relic, List<Integer> chosen, int guarantee) {
        var old = relic.getAppendPropIdList();
        if (old.size() < 4 || chosen.size() != 2 || guarantee > old.size() - 4) return null;
        var types = new ArrayList<FightProperty>();
        for (int id : old.subList(0, 4)) {
            var affix = GameData.getReliquaryAffixDataMap().get(id);
            if (affix == null
                    || affix.getFightProp() == null
                    || types.contains(affix.getFightProp())) return null;
            types.add(affix.getFightProp());
        }
        for (int prop : chosen) if (types.stream().noneMatch(p -> p.getId() == prop)) return null;
        int depot =
                ArtifactTransmuterSystem.normalizeAppendDepot(
                        relic.getItemData().getAppendPropDepotId());
        var pool =
                GameData.getReliquaryAffixDataMap().values().stream()
                        .filter(a -> a.getDepotId() == depot)
                        .toList();
        var base = new ArrayList<Integer>();
        for (var type : types) {
            int id = rollNativeAffix(pool, type, false);
            if (id == 0) return null;
            base.add(id);
        }
        for (int attempt = 0; attempt < 10000; attempt++) {
            var result = new ArrayList<>(base);
            int hits = 0;
            for (int i = 4; i < old.size(); i++) {
                var type = types.get(ThreadLocalRandom.current().nextInt(4));
                int id = rollNativeAffix(pool, type, true);
                if (id == 0) return null;
                result.add(id);
                if (chosen.contains(type.getId())) hits++;
            }
            if (hits >= guarantee) return result;
        }
        return null;
    }

    private static int rollNativeAffix(
            List<ReliquaryAffixData> pool, FightProperty prop, boolean upgrade) {
        long total = 0;
        for (var row : pool)
            if (row.getFightProp() == prop)
                total += Math.max(0, upgrade ? row.getUpgradeWeight() : row.getWeight());
        if (total <= 0) return 0;
        long draw = ThreadLocalRandom.current().nextLong(total);
        for (var row : pool) {
            if (row.getFightProp() != prop) continue;
            draw -= Math.max(0, upgrade ? row.getUpgradeWeight() : row.getWeight());
            if (draw < 0) return row.getId();
        }
        return 0;
    }
}

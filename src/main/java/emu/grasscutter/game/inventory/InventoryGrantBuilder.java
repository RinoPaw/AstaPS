package emu.grasscutter.game.inventory;

import emu.grasscutter.data.GameData;
import emu.grasscutter.data.excels.ItemData;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Materialize a grant without silently truncating equipment quantities or material stacks. */
public final class InventoryGrantBuilder {
    private static final int MAX_INDIVIDUAL_ITEMS_PER_BATCH = 10_000;

    private InventoryGrantBuilder() {}

    public static List<GameItem> create(ItemData definition, int count, int level) {
        if (definition == null || definition.getItemType() == null || count <= 0) {
            throw new IllegalArgumentException("Invalid grant item or quantity");
        }
        ItemType type = definition.getItemType();
        if (type == ItemType.ITEM_WEAPON
                || type == ItemType.ITEM_RELIQUARY
                || type == ItemType.ITEM_TPS_WEAPON
                || definition.isUseOnGain()) {
            if (count > MAX_INDIVIDUAL_ITEMS_PER_BATCH) {
                throw new IllegalArgumentException(
                        "Excessive individual-item grant count " + count);
            }
            List<GameItem> copies = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                GameItem item = new GameItem(definition);
                // Each use-on-gain card applies one effect; never pack several into one card.
                item.setLevel(Math.max(1, level));
                item.setPromoteLevel(GameItem.getMinPromoteLevel(item.getLevel()));
                copies.add(item);
            }
            return copies;
        }
        GameItem item = new GameItem(definition, count);
        item.setLevel(level);
        item.setPromoteLevel(GameItem.getMinPromoteLevel(level));
        return List.of(item);
    }

    /** Construct a batch of weapons after the inventory has admitted the quantity. */
    public static List<GameItem> weapons(
            ItemData data, int count, int level, int refinement) {
        int promoteLevel = GameItem.getMinPromoteLevel(level);
        int totalExp = 0;
        for (int i = 1; i < level; i++) {
            totalExp += GameData.getWeaponExpRequired(data.getRankLevel(), i);
        }

        List<GameItem> items = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            GameItem item = new GameItem(data);
            item.setLevel(level);
            item.setPromoteLevel(promoteLevel);
            item.setTotalExp(totalExp);
            item.setRefinement(refinement - 1);
            items.add(item);
        }
        return items;
    }

    /** Repeat the piece order so every set is constructed before starting the next one. */
    public static List<GameItem> artifacts(
            List<ItemData> pieces, int count, int level, int mainPropId, List<Integer> appendPropIds) {
        List<Supplier<GameItem>> factories = pieces.stream()
                .map(data -> artifactFactory(data, level, mainPropId, appendPropIds))
                .toList();
        List<GameItem> items = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            items.add(factories.get(i % factories.size()).get());
        }
        return items;
    }

    private static Supplier<GameItem> artifactFactory(
            ItemData data, int level, int mainPropId, List<Integer> appendPropIds) {
        int accumulatedExp = 0;
        for (int i = 1; i < level; i++) {
            accumulatedExp += GameData.getRelicExpRequired(data.getRankLevel(), i);
        }
        int totalExp = accumulatedExp;
        int affixCount = data.getAppendPropNum() + (level - 1) / 4;

        return () -> {
            GameItem item = new GameItem(data);
            item.setLevel(level);
            item.setTotalExp(totalExp);
            if (mainPropId > 0) item.setMainPropId(mainPropId);
            if (appendPropIds != null) {
                item.getAppendPropIdList().clear();
                item.getAppendPropIdList().addAll(appendPropIds);
            }
            item.addAppendProps(affixCount - item.getAppendPropIdList().size());
            return item;
        };
    }
}

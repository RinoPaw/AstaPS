package emu.grasscutter.command.commands;

import static emu.grasscutter.GameConstants.ILLEGAL_RELICS;

import emu.grasscutter.command.Command;
import emu.grasscutter.command.CommandHandler;
import emu.grasscutter.command.CommandOutput;
import emu.grasscutter.data.GameData;
import emu.grasscutter.data.GameDepot;
import emu.grasscutter.data.NameIndex;
import emu.grasscutter.data.GenshinResourceIds;
import emu.grasscutter.data.ResourceId;
import emu.grasscutter.data.ResourceRegistry;
import emu.grasscutter.data.excels.ItemData;
import emu.grasscutter.data.excels.avatar.AvatarData;
import emu.grasscutter.data.excels.reliquary.ReliquaryAffixData;
import emu.grasscutter.data.excels.reliquary.ReliquaryMainPropData;
import emu.grasscutter.game.avatar.Avatar;
import emu.grasscutter.game.inventory.GameItem;
import emu.grasscutter.game.inventory.InventoryAddResult;
import emu.grasscutter.game.inventory.InventoryGrantBuilder;
import emu.grasscutter.game.inventory.ItemType;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.game.props.ActionReason;
import emu.grasscutter.game.props.FightProperty;
import emu.grasscutter.game.world.Position;
import emu.grasscutter.game.world.Scene;
import emu.grasscutter.game.world.World;
import emu.grasscutter.server.packet.send.PacketAvatarPropNotify;
import emu.grasscutter.server.packet.send.PacketSceneEntityAppearNotify;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import picocli.CommandLine;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

@Command(
        label = "give",
        aliases = {"g"},
        permission = "player.give",
        permissionTargeted = "player.give.others",
        leadingTargetOnly = true,
        threading = true)
public final class GiveCommand implements CommandHandler {
    private static final int DEFAULT_LEVEL = 1;
    private static final int MAX_LEVEL = 100;

    @Override
    public CommandLine createCommandLine(Player sender, Player targetPlayer) {
        return new CommandLine(new Args(sender, targetPlayer));
    }

    @CommandLine.Command(name = "give")
    private final class Args implements Callable<Integer> {
        private final Player sender;
        private final Player targetPlayer;

        @Parameters(index = "0", arity = "0..1", paramLabel = "<id|resource-id|beyond>")
        private String target;

        @Parameters(index = "1", arity = "0..1", defaultValue = "1", paramLabel = "<count>")
        private String count;

        @Option(names = "--level", paramLabel = "<level>")
        private Integer level;

        @Option(names = "--refinement", paramLabel = "<1-5>")
        private Integer refinement;

        @Option(names = "--constellation", paramLabel = "<0-6>")
        private Integer constellation;

        @Option(names = "--ascension", paramLabel = "<0-6>")
        private Integer ascension;

        @Option(names = "--skill-level", paramLabel = "<level>")
        private Integer skillLevel;

        @Option(names = "--normal-attack-level", paramLabel = "<level>")
        private Integer normalAttackLevel;

        @Option(names = "--elemental-skill-level", paramLabel = "<level>")
        private Integer elementalSkillLevel;

        @Option(names = "--elemental-burst-level", paramLabel = "<level>")
        private Integer elementalBurstLevel;

        @Option(names = "--main-stat", paramLabel = "<id|stat>")
        private String mainStat;

        @Option(names = "--substat", paramLabel = "<id|stat[_tier][,rolls]>")
        private List<String> substats = new ArrayList<>();

        private Args(Player sender, Player targetPlayer) {
            this.sender = sender;
            this.targetPlayer = targetPlayer;
        }

        @Override
        public Integer call() {
            if (target == null || target.isBlank()) {
                CommandOutput.sendMessage(sender, GiveCommand.this.getUsageString(sender));
                return 1;
            }
            final int amount;
            try {
                if (!count.matches("[0-9]+")) throw new NumberFormatException();
                amount = Integer.parseInt(count);
                if (amount < 1) throw new NumberFormatException();
            } catch (NumberFormatException invalid) {
                CommandOutput.sendTranslatedMessage(sender, "commands.generic.invalid.amount");
                return 1;
            }
            if (refinement != null && (refinement < 1 || refinement > 5)) {
                CommandOutput.sendMessage(sender, "Refinement must be between 1 and 5.");
                return 1;
            }
            if (constellation != null && (constellation < 0 || constellation > 6)) {
                CommandOutput.sendTranslatedMessage(sender, "commands.setConst.range_error");
                return 1;
            }

            GiveItemParameters param = new GiveItemParameters();
            param.amount = amount;
            param.refinement = refinement == null ? 1 : refinement;
            param.lvl = level == null ? DEFAULT_LEVEL : level;
            param.lvlGiven = level != null;
            param.constellation = constellation == null ? -1 : constellation;
            param.constellationGiven = constellation != null;

            // The upstream Beyond bulk operation has a separate business contract.
            if (target.equalsIgnoreCase("beyond")) {
                if (!validateItemOptions(false, null)) return 1;
                var result = emu.grasscutter.game.beyond.BeyondInventorySystem.grantAll(targetPlayer, amount);
                CommandOutput.sendMessage(sender,
                        "千星奇域物品已发放给 " + targetPlayer.getUid() + "："
                                + result.definitions() + " 种物品，新增 " + result.uniqueUnlocks()
                                + " 项解锁，存入 " + result.stored() + " 个物品。"
                                + (result.rejected() > 0 ? "达到上限或未存入：" + result.rejected() + "。" : ""));
                return 0;
            }
            if (!resolveTarget(sender, target, param)) return 1;
            ItemType itemType = param.data == null ? null : param.data.getItemType();
            if (!validateItemOptions(param.avatarData != null, itemType)) return 1;

            if (param.recipeId > 0) {
                if (amount != 1) {
                    CommandOutput.sendMessage(sender, "A cooking recipe is unlocked once; count must be 1.");
                    return 1;
                }
                if (!targetPlayer.getCookingManager().unlockRecipe(param.recipeId)) {
                    CommandOutput.sendMessage(sender, "Cooking recipe already unlocked: " + target);
                    return 1;
                }
                CommandOutput.sendTranslatedMessage(
                        sender, "commands.give.given", 1, target, targetPlayer.getUid());
                return 0;
            }

            if (param.avatarData != null) {
                if (amount != 1) {
                    CommandOutput.sendMessage(sender, "An avatar is granted once; count must be 1.");
                    return 1;
                }
                Avatar avatar = targetPlayer.getAvatars().getAvatarById(param.avatarData.getId());
                boolean newAvatar = avatar == null;
                if (newAvatar) avatar = new Avatar(param.avatarData);
                final boolean changed;
                try {
                    changed = applyAvatarOptions(avatar, param, newAvatar);
                } catch (IllegalArgumentException invalid) {
                    CommandOutput.sendMessage(sender, invalid.getMessage());
                    return 1;
                }
                if (newAvatar) {
                    targetPlayer.addAvatar(avatar);
                } else if (!changed) {
                    CommandOutput.sendMessage(sender,
                            NameIndex.describe(param.id) + " is already owned and unchanged.");
                    return 0;
                }
                CommandOutput.sendTranslatedMessage(
                        sender,
                        "commands.give.given_avatar",
                        NameIndex.describe(param.id),
                        avatar.getLevel(),
                        targetPlayer.getUid());
                return 0;
            }

            if (param.data == null) {
                CommandOutput.sendTranslatedMessage(sender, "commands.generic.invalid.itemId");
                return 1;
            }

            if (itemType == ItemType.ITEM_RELIQUARY || itemType == ItemType.ITEM_WEAPON) {
                if (itemType == ItemType.ITEM_RELIQUARY) {
                    configureArtifact(sender, param, mainStat, substats);
                    if (!param.setPieces.isEmpty()) {
                        return giveWholeSet(sender, targetPlayer, param);
                    }
                }
                var result = targetPlayer.getInventory().addEquipmentUpToCapacity(
                        itemType, param.amount,
                        count -> itemType == ItemType.ITEM_WEAPON
                                ? InventoryGrantBuilder.weapons(param.data, count, param.lvl, param.refinement)
                                : InventoryGrantBuilder.artifacts(List.of(param.data), count, param.lvl,
                                        param.mainPropId, param.appendPropIdList),
                        ActionReason.SubfieldDrop);
                if (!result.entries().stream().allMatch(InventoryAddResult.Entry::accepted)) {
                    CommandOutput.sendTranslatedMessage(sender, "commands.give.grant_failed");
                    return 1;
                }
                int granted = result.entries().size();
                if (itemType == ItemType.ITEM_WEAPON) {
                    CommandOutput.sendTranslatedMessage(
                            sender,
                            "commands.give.given_with_level_and_refinement",
                            NameIndex.describe(param.id),
                            param.lvl,
                            param.refinement,
                            granted,
                            targetPlayer.getUid());
                } else {
                    CommandOutput.sendTranslatedMessage(
                            sender,
                            "commands.give.given_level",
                            NameIndex.describe(param.id),
                            Math.min(param.lvl, param.data.getMaxLevel()),
                            granted,
                            targetPlayer.getUid());
                }
                reportCapacity(sender, param.amount, granted);
                return 0;
            }

            if ((itemType == ItemType.ITEM_MATERIAL || itemType == ItemType.ITEM_VIRTUAL)
                    && !param.data.isUseOnGain()) {
                var inventory = targetPlayer.getInventory();
                var item = new GameItem(param.data, param.amount);
                var result = itemType == ItemType.ITEM_MATERIAL
                        ? inventory.addMaterialUpToCapacity(item, ActionReason.SubfieldDrop)
                        : inventory.addVirtualItemUpToCapacity(item, ActionReason.SubfieldDrop);
                var entry = result.entries().getFirst();
                switch (entry.status()) {
                    case ADDED, CAPACITY_FULL, STACK_LIMIT -> {
                        CommandOutput.sendTranslatedMessage(sender, "commands.give.given",
                                entry.added(), NameIndex.describe(param.id), targetPlayer.getUid());
                        reportCapacity(sender, param.amount, entry.added());
                        return 0;
                    }
                    default -> {
                        CommandOutput.sendTranslatedMessage(sender, "commands.give.grant_failed");
                        return 1;
                    }
                }
            }

            if (!targetPlayer.getInventory().addItem(
                    new GameItem(param.data, param.amount), ActionReason.SubfieldDrop)) {
                CommandOutput.sendTranslatedMessage(sender, "commands.give.grant_failed");
                return 1;
            }
            CommandOutput.sendTranslatedMessage(
                    sender,
                    "commands.give.given",
                    param.amount,
                    NameIndex.describe(param.id),
                    targetPlayer.getUid());
            return 0;
        }

        private boolean validateItemOptions(boolean avatar, ItemType itemType) {
            boolean weapon = !avatar && itemType == ItemType.ITEM_WEAPON;
            boolean artifact = !avatar && itemType == ItemType.ITEM_RELIQUARY;
            if (level != null && !avatar && !weapon && !artifact) {
                CommandOutput.sendMessage(sender, "--level requires an avatar, weapon, or artifact.");
                return false;
            }
            if (refinement != null && !weapon) {
                CommandOutput.sendMessage(sender, "--refinement requires a weapon.");
                return false;
            }
            if (!avatar && (ascension != null || constellation != null || hasTalentOptions())) {
                CommandOutput.sendMessage(sender, "Ascension, constellation, and talent options require an avatar.");
                return false;
            }
            if ((mainStat != null || !substats.isEmpty()) && !artifact) {
                CommandOutput.sendMessage(sender, "--main-stat and --substat require an artifact.");
                return false;
            }
            return true;
        }

        private boolean hasTalentOptions() {
            return skillLevel != null || normalAttackLevel != null
                    || elementalSkillLevel != null || elementalBurstLevel != null;
        }

        private boolean applyAvatarOptions(Avatar avatar, GiveItemParameters param, boolean newAvatar) {
            int nextLevel = param.lvlGiven ? param.lvl : avatar.getLevel();
            int nextAscension = avatar.getPromoteLevel();
            if (ascension != null) {
                if (ascension < 0 || ascension > 6) {
                    throw new IllegalArgumentException("Ascension must be between 0 and 6.");
                }
                int min = ascension == 0 ? DEFAULT_LEVEL : ascensionCap(param.avatarData, ascension - 1);
                int max = ascensionCap(param.avatarData, ascension);
                nextLevel = Math.clamp(nextLevel, min, max);
                nextAscension = ascension;
            } else if (nextLevel != avatar.getLevel()) {
                nextAscension = Avatar.getMinPromoteLevel(nextLevel);
            }

            Map<Integer, Integer> talents = requestedTalents(avatar);
            int oldConstellation = avatar.getCoreProudSkillLevel();
            boolean constellationChanged = param.constellationGiven && oldConstellation != param.constellation;
            boolean levelChanged = nextLevel != avatar.getLevel()
                    || nextAscension != avatar.getPromoteLevel();
            if (levelChanged) {
                avatar.setLevel(nextLevel);
                avatar.setPromoteLevel(nextAscension);
            }
            boolean talentsChanged = false;
            if (!talents.isEmpty()) {
                var current = avatar.getSkillLevelMap();
                for (var talent : talents.entrySet()) {
                    if (!talent.getValue().equals(current.get(talent.getKey()))) {
                        talentsChanged |= avatar.setSkillLevel(talent.getKey(), talent.getValue());
                    }
                }
            }
            if (constellationChanged) avatar.forceConstellationLevel(param.constellation);
            if (!levelChanged && !talentsChanged && !constellationChanged) return false;

            avatar.recalcStats(true);
            if (!newAvatar) {
                avatar.save();
                targetPlayer.sendPacket(new PacketAvatarPropNotify(avatar));
                if (constellationChanged && param.constellation < oldConstellation) {
                    refreshConstellation(targetPlayer);
                }
            }
            return true;
        }

        private Map<Integer, Integer> requestedTalents(Avatar avatar) {
            if (!hasTalentOptions()) return Map.of();
            if (skillLevel != null && (skillLevel < 1 || skillLevel > 15)) {
                throw new IllegalArgumentException("Talent levels must be between 1 and 15.");
            }
            var depot = avatar.getSkillDepot();
            if (depot == null) throw new IllegalArgumentException("This avatar has no talent data.");
            var skills = depot.getSkills();
            Map<Integer, Integer> talents = new LinkedHashMap<>();
            addTalent(talents, skills.isEmpty() ? 0 : skills.getFirst(), normalAttackLevel);
            addTalent(talents, skills.size() < 2 ? 0 : skills.get(1), elementalSkillLevel);
            addTalent(talents, depot.getEnergySkill(), elementalBurstLevel);
            if (talents.isEmpty()) throw new IllegalArgumentException("This avatar has no matching talents.");
            return talents;
        }

        private void addTalent(Map<Integer, Integer> talents, int skill, Integer override) {
            Integer requested = override == null ? skillLevel : override;
            if (requested == null || skill <= 0 && override == null) return;
            if (skill <= 0 || requested < 1 || !Avatar.canSetSkillLevel(skill, requested)) {
                throw new IllegalArgumentException("This avatar does not support the requested talent level.");
            }
            talents.put(skill, requested);
        }
    }

    private static boolean resolveTarget(
            Player sender, String input, GiveItemParameters param) {
        if (input.startsWith("genshin.")) {
            try {
                ResourceId resource = ResourceId.parse(input);
                String resourceType = resource.size() > 1 ? resource.segment(1) : "";
                // Artifact-set, avatar and cooking-definition identifiers are separate
                // command domains. A fully specified inventory item always uses the
                // exact same dictionary as LootCSS and loot.yaml.
                boolean artifactSet = "artifact".equals(resourceType) && resource.size() == 3;
                boolean cookingDefinition = "recipe".equals(resourceType)
                        && resource.size() == 3;
                int nativeId = artifactSet || cookingDefinition || "avatar".equals(resourceType)
                        ? GenshinResourceIds.current().resolve(input)
                        : ResourceRegistry.current().resolve(input);
                if (artifactSet) {
                    param.setPieces = NameIndex.bestPiecesForSet(nativeId);
                    param.id = param.setPieces.get(0);
                } else if (cookingDefinition) {
                    param.recipeId = nativeId;
                    return true;
                } else {
                    param.id = nativeId;
                }
            } catch (IllegalArgumentException e) {
                CommandOutput.sendMessage(sender, "Invalid resource: " + e.getMessage());
                return false;
            }
        } else {
            try {
                if (!input.matches("[0-9]+")) throw new NumberFormatException();
                param.id = Integer.parseInt(input);
                if (param.id < 1) throw new NumberFormatException();
            } catch (NumberFormatException invalid) {
                CommandOutput.sendTranslatedMessage(sender, "commands.generic.invalid.itemId");
                return false;
            }
        }

        param.data = GameData.getItemDataMap().get(param.id);
        param.avatarData = GameData.getAvatarDataMap().get(param.id);

        if (param.data != null && param.data.getItemType() == ItemType.ITEM_RELIQUARY) {
            int requested = param.lvlGiven ? param.lvl : 0;
            int maxLevel = param.data.getMaxLevel() - 1;
            for (int piece : param.setPieces) {
                ItemData data = GameData.getItemDataMap().get(piece);
                if (data == null) {
                    CommandOutput.sendTranslatedMessage(sender, "commands.give.grant_failed");
                    return false;
                }
                maxLevel = Math.min(maxLevel, data.getMaxLevel() - 1);
            }
            if (requested < 0 || requested > maxLevel) {
                CommandOutput.sendMessage(sender,
                        "Artifact level must be between +0 and +%d.".formatted(maxLevel));
                return false;
            }
            param.lvl = requested + 1;
            if (ILLEGAL_RELICS.contains(param.id)) {
                CommandOutput.sendTranslatedMessage(sender, "commands.give.illegal_relic");
            }
        } else if ((param.avatarData != null
                        || param.data != null && param.data.getItemType() == ItemType.ITEM_WEAPON)
                && (param.lvl < DEFAULT_LEVEL || param.lvl > MAX_LEVEL)) {
            CommandOutput.sendMessage(sender,
                    "Level must be between %d and %d.".formatted(DEFAULT_LEVEL, MAX_LEVEL));
            return false;
        }
        return true;
    }

    private static void configureArtifact(
            Player sender, GiveItemParameters param, String mainStat, List<String> substats) {
        try {
            if (mainStat != null) {
                try {
                    param.mainPropId = Integer.parseInt(mainStat);
                } catch (NumberFormatException ignored) {
                    param.mainPropId =
                            getArtifactMainProp(
                                    param.data, FightProperty.getPropByShortName(mainStat));
                }
            }
            if (substats != null && !substats.isEmpty()) {
                param.appendPropIdList = new ArrayList<>();
                for (String raw : substats) {
                    String[] rollParts = raw.split(",", 2);
                    int rolls = rollParts.length == 2 ? Math.min(Integer.parseInt(rollParts[1]), 200) : 1;
                    int appendId = getAppendPropId(rollParts[0], param.data);
                    for (int i = 0; i < rolls; i++) param.appendPropIdList.add(appendId);
                }
            }
        } catch (IllegalArgumentException exception) {
            CommandOutput.sendTranslatedMessage(sender, "commands.execution.argument_error");
            throw exception;
        }
    }

    private static int ascensionCap(AvatarData avatar, int tier) {
        var row = GameData.getAvatarPromoteData(avatar.getAvatarPromoteId(), tier);
        return row == null ? switch (tier) {
            case 0 -> 20;
            case 1 -> 40;
            default -> 30 + tier * 10;
        } : row.getUnlockMaxLevel();
    }

    private static void refreshConstellation(Player player) {
        World world = player.getWorld();
        Scene scene = player.getScene();
        Position pos = player.getPosition();
        world.transferPlayerToScene(player, 1, pos);
        world.transferPlayerToScene(player, scene.getId(), pos);
        scene.broadcastPacket(new PacketSceneEntityAppearNotify(player));
    }

    private static void reportCapacity(Player sender, int requested, int granted) {
        if (granted < requested) {
            CommandOutput.sendMessage(sender,
                    "Requested %d; granted %d (inventory capacity).".formatted(requested, granted));
        }
    }

    private static int getArtifactMainProp(ItemData itemData, FightProperty prop) {
        if (prop != FightProperty.FIGHT_PROP_NONE) {
            for (ReliquaryMainPropData data : GameDepot.getRelicMainPropList(itemData.getMainPropDepotId())) {
                if (data.getWeight() > 0 && data.getFightProp() == prop) return data.getId();
            }
        }
        throw new IllegalArgumentException();
    }

    private static List<Integer> getArtifactAffixes(ItemData itemData, FightProperty prop) {
        if (prop == FightProperty.FIGHT_PROP_NONE) throw new IllegalArgumentException();
        List<Integer> affixes = new ArrayList<>();
        for (ReliquaryAffixData data : GameDepot.getRelicAffixList(itemData.getAppendPropDepotId())) {
            if (data.getWeight() > 0 && data.getFightProp() == prop) affixes.add(data.getId());
        }
        return affixes;
    }

    private static int getAppendPropId(String text, ItemData itemData) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException ignored) {
            String[] parts = text.split("_");
            int tier = parts.length > 1 ? Integer.parseInt(parts[1]) : 4;
            List<Integer> substats =
                    getArtifactAffixes(itemData, FightProperty.getPropByShortName(parts[0]));
            if (substats.isEmpty()) throw new IllegalArgumentException();
            int index = Math.min(Math.max(0, tier - 1), substats.size() - 1);
            return substats.get(index);
        }
    }

    private static int giveWholeSet(Player sender, Player targetPlayer, GiveItemParameters param) {
        List<ItemData> pieces = new ArrayList<>(param.setPieces.size());
        for (int piece : param.setPieces) {
            ItemData data = GameData.getItemDataMap().get(piece);
            if (data == null) {
                CommandOutput.sendTranslatedMessage(sender, "commands.give.grant_failed");
                return 1;
            }
            pieces.add(data);
        }

        int setSize = pieces.size();
        var result = targetPlayer.getInventory().addEquipmentUpToCapacity(
                ItemType.ITEM_RELIQUARY, (long) param.amount * setSize,
                count -> InventoryGrantBuilder.artifacts(pieces, count, param.lvl, 0, null),
                ActionReason.SubfieldDrop);
        if (!result.entries().stream().allMatch(InventoryAddResult.Entry::accepted)) {
            CommandOutput.sendTranslatedMessage(sender, "commands.give.grant_failed");
            return 1;
        }
        int granted = result.entries().size();
        CommandOutput.sendTranslatedMessage(
                sender, "commands.give.given", granted, "artifacts of the set", targetPlayer.getUid());
        if (granted / setSize < param.amount) {
            CommandOutput.sendMessage(sender,
                    "Requested %d set(s); granted %d complete set(s) and %d extra piece(s) (inventory capacity)."
                            .formatted(param.amount, granted / setSize, granted % setSize));
        }
        return 0;
    }

    private static final class GiveItemParameters {
        private int id;
        private int lvl;
        private int amount = 1;
        private int refinement = 1;
        private int constellation = -1;
        private int mainPropId = -1;
        private List<Integer> appendPropIdList;
        private List<Integer> setPieces = List.of();
        private ItemData data;
        private AvatarData avatarData;
        private int recipeId;
        private boolean lvlGiven;
        private boolean constellationGiven;
    }
}

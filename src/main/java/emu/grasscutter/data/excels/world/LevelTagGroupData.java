package emu.grasscutter.data.excels.world;

import com.google.gson.annotations.SerializedName;
import emu.grasscutter.data.GameResource;
import emu.grasscutter.data.ResourceType;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.Getter;

@ResourceType(name = "LevelTagGroupsExcelConfigData.json")
public class LevelTagGroupData extends GameResource {
    @SerializedName(
            value = "ID",
            alternate = {"id"})
    private int id;

    @Getter private List<LevelTagGroupEntry> levelTagGroupList;

    @SerializedName(
            value = "initialLevelTagIdList",
            alternate = {"DDHPDJNLNJC"})
    @Getter
    private List<Integer> initialLevelTagIdList;

    @Override
    public int getId() {
        return this.id;
    }

    public Set<Integer> getAllLevelTagIds() {
        var ids = new HashSet<Integer>();
        if (this.levelTagGroupList != null) {
            for (var entry : this.levelTagGroupList) {
                if (entry != null && entry.getLevelTagIdList() != null) {
                    ids.addAll(entry.getLevelTagIdList());
                }
            }
        }
        if (this.initialLevelTagIdList != null) {
            ids.addAll(this.initialLevelTagIdList);
        }
        return ids;
    }

    public static class LevelTagGroupEntry {
        @Getter private List<Integer> levelTagIdList;
    }
}

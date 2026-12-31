package emu.grasscutter.data.excels.world;

import com.google.gson.annotations.SerializedName;
import emu.grasscutter.data.GameResource;
import emu.grasscutter.data.ResourceType;
import java.util.List;
import lombok.Getter;

@ResourceType(name = "LevelTagExcelConfigData.json")
public class LevelTagData extends GameResource {
    @SerializedName(
            value = "ID",
            alternate = {"id"})
    private int id;

    @Getter private int sceneId;
    @Getter private List<Integer> addSceneTagIdList;
    @Getter private List<Integer> removeSceneTagIdList;
    @Getter private List<Integer> loadDynamicGroupList;
    @Getter private boolean levelTagCanFixTime;
    @Getter private int levelTagFixedEnviroTime;

    @Override
    public int getId() {
        return this.id;
    }
}

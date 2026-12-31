package emu.grasscutter.game.managers.energy;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.data.excels.monster.MonsterData;
import emu.grasscutter.utils.JsonUtils;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class MonsterEnergyThresholdTest {
    @Test
    void decodeCurrentAndLegacyFieldNames() {
        var data = JsonUtils.decode("{hpDrops:[{hpPercent:75,dropId:21},{HpPercent:50,DropId:22}]}",
                MonsterData.class);
        assertEquals(75, data.getHpDrops().get(0).getHpPercent());
        assertEquals(21, data.getHpDrops().get(0).getDropId());
        assertEquals(50, data.getHpDrops().get(1).getHpPercent());
        assertEquals(22, data.getHpDrops().get(1).getDropId());
    }

    private List<Integer> drops(String config, float before, float after, float maxHp) {
        var drops = new ArrayList<Integer>();
        EnergyManager.forEachEnergyDrop(JsonUtils.decode(config, MonsterData.class),
                before, after, maxHp, drops::add);
        return drops;
    }

    @Test
    void exactCrossingsCountOnceEvenWhenTwoThresholdsShareAnId() {
        String config = "{type:'MONSTER_BOSS',killDropId:7,hpDrops:["
                + "{hpPercent:75,dropId:1},{hpPercent:50,dropId:1},{hpPercent:25,dropId:2}]}";
        assertEquals(List.of(1, 1), drops(config, 200, 100, 200));
        assertEquals(List.of(2, 7), drops(config, 100, -2, 200));
        assertEquals(List.of(1, 1, 2, 7), drops(config, 200, 0, 200));
        assertTrue(drops(config, 0, -2, 200).isEmpty());
        assertTrue(drops(config, 40, 180, 200).isEmpty());
        assertTrue(drops(config, 200, Float.NaN, 200).isEmpty());
    }

    @Test
    void badRowsOrMissingMaxHpDoNotMaskARealKill() {
        String config = "{type:'MONSTER_ORDINARY',killDropId:7,hpDrops:[null,"
                + "{dropId:3},{hpPercent:101,dropId:3},{hpPercent:50,dropId:-1},"
                + "{hpPercent:50,dropId:2}]}";
        assertEquals(List.of(2, 7), drops(config, 100, 0, 100));
        assertEquals(List.of(7), drops(config, 100, 0, 0));
        assertEquals(List.of(7), drops("{type:'MONSTER_ORDINARY',killDropId:7}", 100, 0, 100));
        assertTrue(drops(config.replace("ORDINARY", "FISH"), 100, 0, 100).isEmpty());
    }
}

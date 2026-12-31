package emu.grasscutter.game.ability;

import static org.junit.jupiter.api.Assertions.assertEquals;

import emu.grasscutter.data.ResourceLoader.OpenConfigData;
import emu.grasscutter.data.binout.AbilityData;
import emu.grasscutter.data.binout.OpenConfigEntry;
import emu.grasscutter.utils.JsonUtils;
import it.unimi.dsi.fastutil.objects.Object2FloatOpenHashMap;
import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class YanfeiScarletSealTest {
    private static final String CAP = "Feiyan_ExtraAttack_MaxCount";
    private static final String C6 = "Feiyan_Constellation_6";

    private static OpenConfigEntry talent(String name, String ability, String key) {
        String json =
                """
                [{"$type":"ModifyAbility","abilityName":"%s","paramSpecial":"%s","paramDelta":"%%1"}]
                """
                        .formatted(ability, key);
        return new OpenConfigEntry(name, JsonUtils.decode(json, OpenConfigData[].class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ExtraAttack_Weight_Handler", "ExtraAttack_Weight_Clear", "ElementalBurst"})
    void sixthConstellationAddsOneSealOnce(String suffix) {
        var data = new AbilityData();
        data.abilityName = "Avatar_Feiyan_" + suffix;
        data.abilitySpecials = Map.of(CAP, 3f);
        var specials = new Object2FloatOpenHashMap<>(data.abilitySpecials);
        var entry = talent(C6, data.abilityName, CAP);

        for (int i = 0; i < 2; i++) {
            Ability.applyConstellationParams(data, specials, entry, new float[] {1f});
            assertEquals(4f, specials.getFloat(CAP));
        }
        assertEquals(3f, data.abilitySpecials.get(CAP).floatValue());
    }

    @ParameterizedTest
    @ValueSource(strings = {"otherTalent", "otherKey"})
    void unrelatedSettersKeepReplacementSemantics(String control) {
        var data = new AbilityData();
        data.abilityName = "Avatar_Feiyan_ExtraAttack_Weight_Handler";
        String key = control.equals("otherKey") ? "Feiyan_WeightReduceStaminaRatio" : CAP;
        String name = control.equals("otherTalent") ? "Feiyan_Constellation_1" : C6;
        data.abilitySpecials = Map.of(key, 3f);
        var specials = new Object2FloatOpenHashMap<>(data.abilitySpecials);

        Ability.applyConstellationParams(
                data, specials, talent(name, data.abilityName, key), new float[] {1f});
        assertEquals(1f, specials.getFloat(key));
    }
}

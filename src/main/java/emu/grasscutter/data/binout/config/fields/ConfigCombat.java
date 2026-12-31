package emu.grasscutter.data.binout.config.fields;

import java.io.Serializable;
import java.util.Map;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ConfigCombat {
    // There are more values that can be added that might be useful in the json
    ConfigCombatProperty property;
    ConfigCombatSummon summon;

    // Animation names vary by avatar and stance. Only retain the tag needed to classify a hit.
    Map<String, AttackEvent> animEvents;

    public record AttackEvent(AttackInfo attackInfo) implements Serializable {}

    public record AttackInfo(String attackTag) implements Serializable {}

    /**
     * How the model dies. Vehicles need it: it is the only place the length of their death is
     * written.
     */
    ConfigCombatDie die;
}

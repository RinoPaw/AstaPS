package emu.grasscutter.game.beyond;

import dev.morphia.annotations.Entity;

import lombok.Getter;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Embedded in the player document. Cosmetic values are their first acquisition time. */
@Entity(useDiscriminator = false)
@Getter
public final class BeyondInventoryState {
    private Map<Integer, Integer> materials = new HashMap<>();
    private Map<Integer, Integer> costumes = new HashMap<>();
    private Map<Integer, Integer> suits = new HashMap<>();
    private Map<Integer, Integer> drawings = new HashMap<>();
    private Map<Integer, Integer> poses = new HashMap<>();
    private Map<Integer, Integer> emojis = new HashMap<>();
    private Map<Integer, Integer> transferEffects = new HashMap<>();
    private Set<Integer> hallThemes = new HashSet<>();
}

package emu.grasscutter.game.quest.enums;

import static emu.grasscutter.game.quest.enums.LogicType.*;
import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.ServerResourceFixture;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
final class LogicOperatorParityTest {
    @Test
    void compoundOperatorsAgreeWithTruthTablesAtEveryValidWidth() {
        for (int size = 3; size <= 5; size++) {
            for (int bits = 0; bits < (1 << size); bits++) {
                int[] flags = new int[size];
                List<BooleanSupplier> predicates = new ArrayList<>();
                for (int i = 0; i < size; i++) {
                    boolean bit = (bits & (1 << i)) != 0;
                    flags[i] = bit ? 1 : 0;
                    predicates.add(() -> bit);
                }
                boolean a = (bits & 1) != 0;
                boolean b = (bits & 2) != 0;
                int all = (1 << size) - 1;
                for (var op : LogicType.values()) {
                    if (op == LOGIC_NONE) continue;
                    boolean expected = switch (op) {
                        case LOGIC_AND -> bits == all;
                        case LOGIC_OR -> bits != 0;
                        case LOGIC_NOT -> bits == 0;
                        case LOGIC_A_AND_ETCOR -> a && (bits >> 1) != 0;
                        case LOGIC_A_AND_B_AND_ETCOR -> a && b && (bits >> 2) != 0;
                        case LOGIC_A_OR_ETCAND -> a || (bits >> 1) == (all >> 1);
                        case LOGIC_A_OR_B_OR_ETCAND -> a || b || (bits >> 2) == (all >> 2);
                        case LOGIC_A_AND_B_OR_ETCAND -> (a && b) || (bits >> 2) == (all >> 2);
                        default -> throw new AssertionError(op);
                    };
                    String context = op + " size=" + size + " bits=" + bits;
                    assertEquals(expected, calculate(op, flags), context);
                    assertEquals(expected, calculate(op, predicates), context);
                }
            }
        }
    }

    @Test
    void missingOperandsCannotThrowOrMakeAnEmptyTailSucceed() {
        assertFalse(calculate(LOGIC_A_AND_B_AND_ETCOR, new int[] {1}));
        assertFalse(calculate(LOGIC_A_OR_B_OR_ETCAND, new int[] {0}));
        assertFalse(calculate(LOGIC_A_OR_ETCAND, new int[] {0}));
        assertFalse(calculate(LOGIC_A_AND_B_OR_ETCAND, new int[] {0, 1}));
        assertFalse(calculate(LOGIC_A_AND_B_AND_ETCOR, List.of(() -> true, () -> true)));
        assertTrue(calculate(LOGIC_A_AND_B_OR_ETCAND, List.of(() -> true, () -> true)));
        assertTrue(calculate(LOGIC_A_OR_B_OR_ETCAND, new int[] {1}));
    }

    @Test
    void predicatesStopAtTheFirstDecisiveOperand() {
        BooleanSupplier never = () -> { throw new AssertionError("unexpected evaluation"); };
        assertTrue(calculate(LOGIC_A_OR_ETCAND, List.of(() -> true, never)));
        assertFalse(calculate(LOGIC_A_AND_B_AND_ETCOR, List.of(() -> false, never, never)));
        assertTrue(calculate(LOGIC_A_AND_B_AND_ETCOR,
                List.of(() -> true, () -> true, () -> true, never)));
        assertFalse(calculate(LOGIC_NOT, List.of(() -> true, never)));
    }

    @Test
    void preserveDefaultsForQuestFlagsAndActivityPredicates() {
        assertTrue(calculate(LOGIC_NONE, new int[] {0, 1}));
        assertFalse(calculate(null, new int[] {0, 1}));
        assertTrue(calculate(LOGIC_OR, new int[0]));
        assertFalse(calculate(LOGIC_OR, List.of()));
        assertTrue(calculate(LOGIC_AND, List.of()));
        assertFalse(calculate(LOGIC_NONE, List.of(() -> true)));
    }
}

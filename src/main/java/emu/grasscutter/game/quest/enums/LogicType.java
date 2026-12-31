package emu.grasscutter.game.quest.enums;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;
import org.jetbrains.annotations.NotNull;

public enum LogicType {
    LOGIC_NONE(0),
    LOGIC_AND(1),
    LOGIC_OR(2),
    LOGIC_NOT(3),
    LOGIC_A_AND_ETCOR(4),
    LOGIC_A_AND_B_AND_ETCOR(5),
    LOGIC_A_OR_ETCAND(6),
    LOGIC_A_OR_B_OR_ETCAND(7),
    LOGIC_A_AND_B_OR_ETCAND(8);

    private final int value;

    LogicType(int id) {
        this.value = id;
    }

    public static boolean calculate(LogicType logicType, int[] progress) {
        if (progress.length == 0) {
            return true;
        }

        if (logicType == null) {
            return progress[0] == 1;
        }

        return evaluate(logicType, progress.length, i -> progress[i] == 1);
    }

    public static boolean calculate(
            @NotNull LogicType logicType, List<BooleanSupplier> predicates) {
        if (logicType == LOGIC_NONE) return false;
        return evaluate(logicType, predicates.size(), i -> predicates.get(i).getAsBoolean());
    }

    // Keep the two representations lazy and in sync. A missing tail is not a satisfied AND.
    private static boolean evaluate(LogicType op, int size, IntPredicate test) {
        return switch (op) {
            case LOGIC_AND -> IntStream.range(0, size).allMatch(test);
            case LOGIC_NONE, LOGIC_OR -> IntStream.range(0, size).anyMatch(test);
            case LOGIC_NOT -> IntStream.range(0, size).noneMatch(test);
            case LOGIC_A_AND_ETCOR ->
                    size > 1 && test.test(0) && IntStream.range(1, size).anyMatch(test);
            case LOGIC_A_AND_B_AND_ETCOR ->
                    size > 2 && test.test(0) && test.test(1) && IntStream.range(2, size).anyMatch(test);
            case LOGIC_A_OR_ETCAND ->
                    (size > 0 && test.test(0)) || (size > 1 && IntStream.range(1, size).allMatch(test));
            case LOGIC_A_OR_B_OR_ETCAND ->
                    (size > 0 && test.test(0)) || (size > 1 && test.test(1))
                            || (size > 2 && IntStream.range(2, size).allMatch(test));
            case LOGIC_A_AND_B_OR_ETCAND ->
                    (size > 1 && test.test(0) && test.test(1))
                            || (size > 2 && IntStream.range(2, size).allMatch(test));
        };
    }

    public int getValue() {
        return value;
    }
}

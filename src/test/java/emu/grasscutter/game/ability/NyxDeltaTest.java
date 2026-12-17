package emu.grasscutter.game.ability;

import static org.junit.jupiter.api.Assertions.*;

import com.google.protobuf.ByteString;
import emu.grasscutter.net.proto.AbilityMetaChangeNyxValueOuterClass.AbilityMetaChangeNyxValue;
import java.io.IOException;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

final class NyxDeltaTest {
    private static float read(String hex) throws IOException {
        return NyxHelper.readNyxDelta(ByteString.copyFrom(HexFormat.of().parseHex(hex)));
    }

    @Test
    void effectiveAmountWinsRegardlessOfOrderOrZero() throws IOException {
        // Field 14 requests +32, field 7 reports the actual change of -8.
        assertEquals(-8f, read("75000000423d000000c1"));
        assertEquals(-8f, read("3d000000c17500000042"));
        assertEquals(0f, read("75000000423d00000000"));
        assertEquals(0f, read("3d000000007500000042"));
        assertEquals(32f, read("7500000042"));
        assertEquals(2.5f, NyxHelper.readNyxDelta(
                AbilityMetaChangeNyxValue.newBuilder().setEffectiveDelta(2.5f).build().toByteString()));
    }

    @Test
    void obsoleteFieldsAreIgnoredAndIncompleteDataIsRejected() throws IOException {
        assertEquals(0f, read("0d0000004215000000c1"));
        assertEquals(0f, read(""));
        assertThrows(IOException.class, () -> read("3d00"));
    }
}

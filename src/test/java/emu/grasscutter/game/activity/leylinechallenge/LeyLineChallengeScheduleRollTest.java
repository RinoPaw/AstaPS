package emu.grasscutter.game.activity.leylinechallenge;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class LeyLineChallengeScheduleRollTest {
    private static final ZoneId CN = ZoneId.of("Asia/Shanghai");

    private static long epoch(int year, int month, int day, int hour, int min, int sec) {
        return LocalDateTime.of(year, month, day, hour, min, sec).atZone(CN).toEpochSecond();
    }

    @Test
    @DisplayName("resolveSchedule rolls latest Stygian schedule forward after its end date without gaps")
    void resolveScheduleRollsLatestForwardAfterEndDate() {
        long s13Begin = epoch(2026, 11, 11, 10, 0, 0);
        long s13End = epoch(2026, 12, 23, 9, 59, 59);
        var s13 =
                new LeyLineChallengeData.Schedule(
                        5269013,
                        s13Begin,
                        s13End,
                        List.of(101301, 101302, 101303, 101304, 101305, 101306),
                        1526911);
        var schedules = List.of(s13);

        // Inside the original window: returned verbatim
        long inside = epoch(2026, 12, 1, 12, 0, 0);
        var activeOriginal = LeyLineChallengeData.resolveSchedule(schedules, inside);
        assertEquals(s13, activeOriginal);
        assertTrue(LeyLineChallengeData.isScheduleActive(activeOriginal, inside));

        // 1 second after original end (2026-12-23 10:00:00 CST): rolls into next 42-day cycle
        long boundary = epoch(2026, 12, 23, 10, 0, 0);
        var rolled1 = LeyLineChallengeData.resolveSchedule(schedules, boundary);
        assertNotNull(rolled1);
        assertEquals(5269013, rolled1.id());
        assertEquals(s13.levelIds(), rolled1.levelIds());
        assertEquals(boundary, rolled1.begin());
        assertEquals(epoch(2027, 2, 3, 9, 59, 59), rolled1.end());
        assertTrue(LeyLineChallengeData.isScheduleActive(rolled1, boundary));

        // Day after expiry (2026-12-24 16:30:00 CST): still active inside cycle 1
        long dec24 = epoch(2026, 12, 24, 16, 30, 0);
        var rolledDec24 = LeyLineChallengeData.resolveSchedule(schedules, dec24);
        assertTrue(LeyLineChallengeData.isScheduleActive(rolledDec24, dec24));
        assertEquals(rolled1.end(), rolledDec24.end());

        // Far future (several cycles ahead): stays active
        long farFuture = epoch(2027, 8, 15, 0, 0, 0);
        var rolledFuture = LeyLineChallengeData.resolveSchedule(schedules, farFuture);
        assertTrue(LeyLineChallengeData.isScheduleActive(rolledFuture, farFuture));
        assertTrue(rolledFuture.end() >= farFuture);
    }

    @Test
    @DisplayName("Default ActivityConfig.json keeps activity 5269 active past 2026-12-23")
    void defaultActivityConfigKeepsStygianActive() throws Exception {
        Path cfgPath = Path.of("src/main/resources/defaults/data/ActivityConfig.json");
        var root = JsonParser.parseString(Files.readString(cfgPath, StandardCharsets.UTF_8));
        boolean found = false;
        for (var elem : root.getAsJsonArray()) {
            var obj = elem.getAsJsonObject();
            if (obj.get("activityId").getAsInt() == 5269) {
                found = true;
                var end = OffsetDateTime.parse(obj.get("endTime").getAsString());
                assertTrue(
                        end.isAfter(OffsetDateTime.parse("2026-12-24T00:00:00+08:00")),
                        "Activity 5269 endTime must not be expired: " + end);
            }
        }
        assertTrue(found, "Activity 5269 missing from defaults/data/ActivityConfig.json");
    }
}

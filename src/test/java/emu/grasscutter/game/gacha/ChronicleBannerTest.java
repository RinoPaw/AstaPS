package emu.grasscutter.game.gacha;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.game.Account;
import emu.grasscutter.game.player.Player;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ServerResourceFixture.class)
class ChronicleBannerTest {
    @Test
    void morningWindOffersTheTwo73AvatarCardsForCharting() throws Exception {
        GachaBanner banner;
        try (var input = getClass().getResourceAsStream("/defaults/data/Banners.json")) {
            assertNotNull(input);
            var reader = new InputStreamReader(input, StandardCharsets.UTF_8);
            banner = Arrays.stream(new Gson().fromJson(reader, GachaBanner[].class))
                    .filter(b -> b.getScheduleId() == 6666)
                    .findFirst()
                    .orElseThrow();
        }
        banner.onLoad();
        var player = new Player() {
            @Override
            public Account getAccount() {
                return new Account();
            }
        };
        var progress = player.getGachaInfo().getBannerInfo(banner);
        // The wish protocol carries MaterialExcel card IDs, not the granted avatar IDs.
        for (int card : new int[] {4147, 4149}) {
            assertEquals(1, Arrays.stream(banner.getRateUpItems5()).filter(i -> i == card).count());
            assertTrue(banner.isValidEpitomizedWish(card));
            progress.setWishItemId(card);
            var info = banner.toProto(player);
            assertEquals(1, Collections.frequency(info.getDisplayUp5ItemListList(), card));
            assertEquals(1, Collections.frequency(info.getWishItemIdListList(), card));
            assertEquals(card, info.getWishItemId());
        }
        assertFalse(banner.isValidEpitomizedWish(10000147));
        assertFalse(banner.isValidEpitomizedWish(10000149));
    }
}

package emu.grasscutter.server.http.dispatch;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import emu.grasscutter.net.proto.RegionInfoOuterClass.RegionInfo;
import emu.grasscutter.server.http.HttpServer.UnhandledRequestRouter;
import emu.grasscutter.server.http.handlers.AnnouncementsHandler;
import emu.grasscutter.server.http.handlers.GenericHandler;
import emu.grasscutter.server.http.handlers.LogHandler;
import emu.grasscutter.server.http.objects.ComboTokenReqJson;
import emu.grasscutter.server.http.objects.LoginByPasswordResponseJson;
import emu.grasscutter.server.http.objects.LoginTokenRequestJson;
import emu.grasscutter.server.http.objects.MaPassportJson;
import emu.grasscutter.utils.JsonUtils;
import io.javalin.Javalin;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** End-to-end verification for China (CN) client HTTP, passport, dispatch, and SDK endpoints. */
public final class CnEndpointAdaptationTest {

    @Test
    @DisplayName("CN client version detection handles CN, OS, short, and null strings safely")
    void detectsCnClientVersionsSafely() {
        assertTrue(RegionHandler.isCnClientVersion("CNRELWin7.3.0"));
        assertTrue(RegionHandler.isCnClientVersion("CNRELiOS7.3.0"));
        assertTrue(RegionHandler.isCnClientVersion("CNRELAnd7.3.0"));
        assertTrue(RegionHandler.isCnClientVersion("CN7.3"));
        assertFalse(RegionHandler.isCnClientVersion("OSRELWin7.3.0"));
        assertFalse(RegionHandler.isCnClientVersion("7.3.0"));
        assertFalse(RegionHandler.isCnClientVersion(""));
        assertFalse(RegionHandler.isCnClientVersion(null));
    }

    @Test
    @DisplayName("cur_region custom config switches sdkenv between CN (0) and OS (2)")
    void switchesSdkEnvForCnAndOs() {
        JsonObject cnCfg = RegionHandler.buildRegionCustomConfig(true);
        JsonObject osCfg = RegionHandler.buildRegionCustomConfig(false);

        assertEquals("0", cnCfg.get("sdkenv").getAsString());
        assertEquals("2", osCfg.get("sdkenv").getAsString());
    }

    @Test
    @DisplayName("applyDefaultBeyondUrls populates all 10 Beyond URLs without clobbering custom values")
    void populatesMissingBeyondUrls() {
        RegionInfo.Builder builder =
                RegionInfo.newBuilder().setBeyondDownloadUrl("http://custom.local/dl");
        RegionHandler.applyDefaultBeyondUrls(builder, "http://127.0.0.1:8088/");

        RegionInfo info = builder.build();
        assertEquals("http://custom.local/dl", info.getBeyondDownloadUrl());
        assertEquals("http://127.0.0.1:8088/beyond/file", info.getBeyondFileserverUrl());
        assertEquals("http://127.0.0.1:8088/beyond/profile", info.getBeyondProfilePictureUrl());
        assertEquals("http://127.0.0.1:8088/beyond/front", info.getBeyondClientFrontUrl());
        assertEquals("http://127.0.0.1:8088/beyond/back", info.getBeyondClientBackUrl());
        assertEquals("http://127.0.0.1:8088/beyond/static", info.getBeyondClientStaticUrl());
        assertEquals("http://127.0.0.1:8088/beyond/feedback", info.getBeyondClientFeedbackUrl());
        assertEquals(
                "http://127.0.0.1:8088/beyond/creator_feedback",
                info.getBeyondClientCreatorFeedbackUrl());
        assertEquals("http://127.0.0.1:8088/beyond/community", info.getBeyondCommunityUrl());
        assertEquals(
                "http://127.0.0.1:8088/beyond/highlight", info.getBeyondVersionHighlightUrl());
    }

    @Test
    @DisplayName("CN ma-cn-session JSON extractor handles nested token objects and aid/game_token")
    void extractsNestedCnSessionFields() {
        JsonObject nested =
                JsonParser.parseString(
                                "{\"aid\":\"10001\",\"token\":{\"token_type\":1,\"token\":\"stoken_abc\"}}")
                        .getAsJsonObject();
        assertEquals("10001", AuthenticationHandler.extractJsonString(nested, "mid", "aid", "uid"));
        assertEquals(
                "stoken_abc",
                AuthenticationHandler.extractJsonString(nested, "stoken", "token", "game_token"));

        ComboTokenReqJson.LoginTokenData comboCn =
                JsonUtils.decode(
                        "{\"aid\":\"10001\",\"game_token\":\"gt_xyz\",\"guest\":false}",
                        ComboTokenReqJson.LoginTokenData.class);
        assertNotNull(comboCn);
        assertEquals("10001", comboCn.aid);
        assertEquals("gt_xyz", comboCn.game_token);

        LoginTokenRequestJson shieldCn =
                JsonUtils.decode(
                        "{\"aid\":\"10002\",\"game_token\":\"gt_999\"}",
                        LoginTokenRequestJson.class);
        assertNotNull(shieldCn);
        assertEquals("10002", shieldCn.aid);
        assertEquals("gt_999", shieldCn.game_token);
    }

    @Test
    @DisplayName("CN ma-passport login response serializes realname & device grant bypass fields")
    void serializesCnPassportBypassFields() {
        var rsp = new LoginByPasswordResponseJson();
        rsp.retcode = 0;
        rsp.message = "OK";
        rsp.data = new LoginByPasswordResponseJson.LoginData();
        rsp.data.realname_operation = "None";
        rsp.data.device_grant_required = false;
        rsp.data.safe_moblie_required = false;
        rsp.data.realname_info = new LoginByPasswordResponseJson.RealnameInfo();

        JsonObject json = JsonParser.parseString(MaPassportJson.encode(rsp)).getAsJsonObject();
        JsonObject data = json.getAsJsonObject("data");
        assertEquals("None", data.get("realname_operation").getAsString());
        assertFalse(data.get("device_grant_required").getAsBoolean());
        assertFalse(data.get("safe_moblie_required").getAsBoolean());
        assertFalse(data.getAsJsonObject("realname_info").get("required").getAsBoolean());
    }

    @Test
    @DisplayName("Default ConfigContainer branding uses AstaPS without Chiori/LunaGC remnants")
    void usesAstaPsDefaultConfigBranding() {
        var join = new emu.grasscutter.config.ConfigContainer.JoinOptions();
        var bot = new emu.grasscutter.config.ConfigContainer.ConsoleAccount();
        var region = new emu.grasscutter.config.ConfigContainer.Region();

        assertEquals("Welcome to AstaPS", join.welcomeMessage);
        assertEquals("Welcome to AstaPS 7.3.0", join.welcomeMail.title);
        assertTrue(join.welcomeMail.content.contains("AstaPS"));
        assertEquals("AstaPS", join.welcomeMail.sender);
        assertEquals("AstaPS", bot.nickName);
        assertEquals("Welcome to AstaPS", bot.signature);
        assertEquals("AstaPS", region.Title);
    }

    @Test
    @DisplayName("All CN SDK, config, anti-addiction, announcement, shop, and mi18n routes respond 200 OK")
    void servesAllCnHttpRoutesLive() throws Exception {
        Javalin app =
                Javalin.create(
                        config -> {
                            new AuthenticationHandler().applyRoutes(config.routes);
                            new GenericHandler().applyRoutes(config.routes);
                            new AnnouncementsHandler().applyRoutes(config.routes);
                            new LogHandler().applyRoutes(config.routes);
                            new UnhandledRequestRouter().applyRoutes(config.routes);
                        });
        app.start("127.0.0.1", 0);
        try {
            int port = app.port();
            String base = "http://127.0.0.1:" + port;
            HttpClient client = HttpClient.newHttpClient();

            // 1. Agreement & protocol
            JsonObject agree = getJson(client, base + "/hk4e_cn/mdk/agreement/api/getAgreementInfos");
            assertEquals(0, agree.get("retcode").getAsInt());

            JsonObject proto =
                    postJson(client, base + "/hk4e_cn/combo/granter/api/compareProtocolVersion", "{}");
            assertEquals(0, proto.get("retcode").getAsInt());
            assertFalse(proto.getAsJsonObject("data").get("modified").getAsBoolean());
            assertEquals(
                    "zh-cn",
                    proto.getAsJsonObject("data")
                            .getAsJsonObject("protocol")
                            .get("language")
                            .getAsString());

            // 2. SDK Config & loadConfig
            JsonObject granterCfg = getJson(client, base + "/hk4e_cn/combo/granter/api/getConfig");
            assertEquals(0, granterCfg.get("retcode").getAsInt());

            JsonObject loadCfg = getJson(client, base + "/hk4e_cn/mdk/shield/api/loadConfig");
            assertEquals(0, loadCfg.get("retcode").getAsInt());
            assertEquals("hk4e_cn", loadCfg.getAsJsonObject("data").get("game_key").getAsString());
            assertTrue(loadCfg.getAsJsonObject("data").get("disable_mmt").getAsBoolean());

            // 3. Anti-addiction / pre-verify / captcha / device / fingerprint
            JsonObject beforeVerify =
                    postJson(client, base + "/hk4e_cn/combo/granter/login/beforeVerify", "{}");
            assertEquals(0, beforeVerify.get("retcode").getAsInt());
            assertFalse(
                    beforeVerify
                            .getAsJsonObject("data")
                            .get("is_realname_required")
                            .getAsBoolean());
            assertFalse(
                    beforeVerify
                            .getAsJsonObject("data")
                            .get("is_heartbeat_required")
                            .getAsBoolean());

            for (String postPath :
                    new String[] {
                        "/hk4e_cn/mdk/shield/api/loginCaptcha",
                        "/hk4e_cn/mdk/shield/api/actionTicket",
                        "/account/ma-cn-passport/api/getConfig",
                        "/account/ma-cn-passport/app/getConfig",
                        "/account/ma-cn-session/api/getConfig",
                        "/account/ma-cn-session/app/logout",
                        "/account/ma-cn-verifier/api/createActionTicketBySToken",
                        "/common/aigis/api/checkSmartCaptcha",
                        "/common/aigis/api/createBySmartCaptchaTicket",
                        "/account/device/api/listNewerDevices",
                        "/account/device/api/preGrantByTicket",
                        "/account/device/api/grant",
                        "/device-fp/api/getFp"
                    }) {
                JsonObject res = postJson(client, base + postPath, "{}");
                assertEquals(0, res.get("retcode").getAsInt(), "Expected retcode=0 for " + postPath);
            }

            // 4. Announcements & shopwindow CNY
            JsonObject alertPic = getJson(client, base + "/common/hk4e_cn/announcement/api/getAlertPic");
            assertEquals(0, alertPic.get("retcode").getAsInt());

            JsonObject alertAnn = getJson(client, base + "/common/hk4e_cn/announcement/api/getAlertAnn");
            assertEquals(0, alertAnn.get("retcode").getAsInt());

            JsonObject shop1 =
                    getJson(client, base + "/hk4e_cn/mdk/shopwindow/shopwindow/listPriceTier");
            assertEquals("CNY", shop1.getAsJsonObject("data").get("suggest_currency").getAsString());

            JsonObject shop2 =
                    getJson(client, base + "/hk4e_cn/mdk/shopwindow/shopwindow/listPriceTierV2");
            assertEquals("CNY", shop2.getAsJsonObject("data").get("suggest_currency").getAsString());

            // 5. CN mi18n localization bundle
            JsonObject zhBundle =
                    getJson(
                            client,
                            base + "/admin/mi18n/plat_cn/m2020030410/m2020030410-zh-cn.json");
            assertFalse(zhBundle.keySet().isEmpty());

            // 6. Telemetry upload & fallback
            JsonObject h5 = postJson(client, base + "/h5/upload", "{}");
            assertEquals(0, h5.get("code").getAsInt());

            JsonObject fallback = getJson(client, base + "/unhandled/cn/telemetry");
            assertEquals(0, fallback.get("code").getAsInt());
            assertEquals(0, fallback.get("retcode").getAsInt());
        } finally {
            app.stop();
        }
    }

    private static JsonObject getJson(HttpClient client, String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).GET().build();
        HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, resp.statusCode(), "Expected HTTP 200 for GET " + url);
        return JsonParser.parseString(resp.body()).getAsJsonObject();
    }

    private static JsonObject postJson(HttpClient client, String url, String body) throws Exception {
        HttpRequest req =
                HttpRequest.newBuilder(URI.create(url))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build();
        HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, resp.statusCode(), "Expected HTTP 200 for POST " + url);
        return JsonParser.parseString(resp.body()).getAsJsonObject();
    }
}

package emu.grasscutter.server.http.dispatch;

import static emu.grasscutter.utils.lang.Language.translate;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.auth.AuthenticationSystem;
import emu.grasscutter.auth.MaPassportAuthenticator;
import emu.grasscutter.auth.MaPassportError;
import emu.grasscutter.auth.OAuthAuthenticator.ClientType;
import emu.grasscutter.server.http.Router;
import emu.grasscutter.server.http.objects.*;
import emu.grasscutter.server.http.objects.ComboTokenReqJson.LoginTokenData;
import emu.grasscutter.utils.*;
import io.javalin.config.RoutesConfig;
import io.javalin.http.ContentType;
import io.javalin.http.Context;

/** Handles requests related to authentication. */
public final class AuthenticationHandler implements Router {
    /**
     * @route /hk4e_global/mdk/shield/api/login
     */
    private static void clientLogin(Context ctx) {
        String rawBodyData = ctx.body();
        var bodyData = JsonUtils.decode(rawBodyData, LoginAccountRequestJson.class);
        if (bodyData == null) return;

        var responseData =
                Grasscutter.getAuthenticationSystem()
                        .getPasswordAuthenticator()
                        .authenticate(AuthenticationSystem.fromPasswordRequest(ctx, bodyData));
        ctx.json(responseData);

        Grasscutter.getLogger()
                .debug(translate("messages.dispatch.account.login_attempt", Utils.address(ctx)));
    }

    /**
     * @route /hk4e_global/mdk/shield/api/verify
     */
    private static void tokenLogin(Context ctx) {
        String rawBodyData = ctx.body();
        var bodyData = JsonUtils.decode(rawBodyData, LoginTokenRequestJson.class);
        if (bodyData == null) return;

        var responseData =
                Grasscutter.getAuthenticationSystem()
                        .getTokenAuthenticator()
                        .authenticate(AuthenticationSystem.fromTokenRequest(ctx, bodyData));
        ctx.json(responseData);

        Grasscutter.getLogger()
                .debug(translate("messages.dispatch.account.login_attempt", Utils.address(ctx)));
    }

    /**
     * @route /hk4e_global/combo/granter/login/v2/login
     */
    private static void sessionKeyLogin(Context ctx) {
        String rawBodyData = ctx.body();
        var bodyData = JsonUtils.decode(rawBodyData, ComboTokenReqJson.class);
        if (bodyData == null || bodyData.data == null) return;

        var tokenData = JsonUtils.decode(bodyData.data, LoginTokenData.class);
        var responseData =
                Grasscutter.getAuthenticationSystem()
                        .getSessionKeyAuthenticator()
                        .authenticate(
                                AuthenticationSystem.fromComboTokenRequest(
                                        ctx, bodyData, tokenData));
        ctx.json(responseData);

        Grasscutter.getLogger()
                .debug(translate("messages.dispatch.account.login_attempt", Utils.address(ctx)));
    }

    private static void sendMaPassportResponse(Context ctx, Object response) {
        ctx.status(200);
        ctx.contentType(ContentType.APPLICATION_JSON);
        ctx.result(MaPassportJson.encode(response));
    }

    private static boolean isCnRequest(Context ctx) {
        if (ctx == null) return false;
        String path = ctx.path();
        if (path != null && (path.startsWith("/hk4e_cn/") || path.startsWith("/account/ma-cn-"))) {
            return true;
        }
        String biz = ctx.queryParam("game_biz");
        return "hk4e_cn".equalsIgnoreCase(biz);
    }

    /**
     * @route /hk4e_global/account/ma-passport/api/appLoginByPassword
     * @route /hk4e_cn/account/ma-passport/api/appLoginByPassword
     * @route /account/ma-cn-passport/app/loginByPassword
     */
    private static void maPassportLogin(Context ctx) {
        boolean cn = isCnRequest(ctx);
        Grasscutter.getLogger()
                .info("Ma-passport login request (cn={}) from: {}", cn, Utils.address(ctx));

        try {
            var request = JsonUtils.decode(ctx.body(), LoginByPasswordRequestJson.class);
            if (request == null) {
                Grasscutter.getLogger().warn("Failed to parse Ma-passport login request");
                sendMaPassportResponse(
                        ctx,
                        MaPassportAuthenticator.createLoginErrorResponse(
                                MaPassportError.INVALID_REQUEST));
                return;
            }

            sendMaPassportResponse(ctx, MaPassportAuthenticator.appLoginByPassword(request, cn));
        } catch (Exception e) {
            Grasscutter.getLogger().error("Error in Ma-passport login handler", e);
            sendMaPassportResponse(
                    ctx,
                    MaPassportAuthenticator.createLoginErrorResponse(
                            MaPassportError.INTERNAL_ERROR));
        }
    }

    /**
     * @route /hk4e_global/account/ma-passport/token/verifySToken
     * @route /hk4e_cn/account/ma-passport/token/verifySToken
     * @route /account/ma-cn-passport/token/verifySToken
     */
    private static void maPassportVerify(Context ctx) {
        boolean cn = isCnRequest(ctx);
        Grasscutter.getLogger()
                .info("Ma-passport token verify request (cn={}) from: {}", cn, Utils.address(ctx));

        try {
            var request = JsonUtils.decode(ctx.body(), VerifySTokenRequestJson.class);
            if (request == null) {
                Grasscutter.getLogger().warn("Failed to parse Ma-passport verify request");
                sendMaPassportResponse(
                        ctx,
                        MaPassportAuthenticator.createTokenErrorResponse(
                                MaPassportError.INVALID_REQUEST));
                return;
            }

            sendMaPassportResponse(ctx, MaPassportAuthenticator.verifySToken(request, cn));
        } catch (Exception e) {
            Grasscutter.getLogger().error("Error in Ma-passport verify handler", e);
            sendMaPassportResponse(
                    ctx,
                    MaPassportAuthenticator.createTokenErrorResponse(
                            MaPassportError.INTERNAL_ERROR));
        }
    }

    /**
     * Safely extracts a string field from a JSON object, recursing into nested JSON objects (e.g.
     * CN ma-cn-session/app/verify sending {@code token: { token_type, token }}).
     */
    static String extractJsonString(com.google.gson.JsonObject obj, String... keys) {
        if (obj == null || keys == null) return null;
        for (String k : keys) {
            if (!obj.has(k)) continue;
            var el = obj.get(k);
            if (el == null || el.isJsonNull()) continue;
            if (el.isJsonPrimitive()) {
                String value = el.getAsString();
                if (value != null && !value.isEmpty()) return value;
            } else if (el.isJsonObject()) {
                var nested = el.getAsJsonObject();
                String inner = extractJsonString(nested, keys);
                if (inner != null && !inner.isEmpty()) return inner;
                for (String fallbackKey : new String[] {"value", "id"}) {
                    if (nested.has(fallbackKey) && nested.get(fallbackKey).isJsonPrimitive()) {
                        String value = nested.get(fallbackKey).getAsString();
                        if (value != null && !value.isEmpty()) return value;
                    }
                }
            }
        }
        return null;
    }

    private static String resolveCnSessionId(Context ctx, com.google.gson.JsonObject obj) {
        String id = extractJsonString(obj, "mid", "aid", "uid");
        if ((id == null || id.isEmpty()) && obj != null) {
            for (String containerKey : new String[] {"user_info", "account", "data"}) {
                if (obj.has(containerKey) && obj.get(containerKey).isJsonObject()) {
                    id =
                            extractJsonString(
                                    obj.getAsJsonObject(containerKey), "mid", "aid", "uid");
                    if (id != null && !id.isEmpty()) break;
                }
            }
        }
        if ((id == null || id.isEmpty()) && ctx.header("x-rpc-mid") != null) {
            id = ctx.header("x-rpc-mid");
        }
        if ((id == null || id.isEmpty()) && ctx.header("x-rpc-aid") != null) {
            id = ctx.header("x-rpc-aid");
        }
        return id;
    }

    private static String resolveCnSessionToken(Context ctx, com.google.gson.JsonObject obj) {
        String tok = extractJsonString(obj, "stoken", "token", "game_token");
        if ((tok == null || tok.isEmpty()) && ctx.header("x-rpc-stoken") != null) {
            tok = ctx.header("x-rpc-stoken");
        }
        return tok;
    }

    /**
     * Handles CN ma-cn-session endpoints: /app/verify, /app/getUserInfo, /app/exchange,
     * /app/getTokenByGameToken, and /app/verifyGameToken.
     */
    private static void maCnSessionHandler(Context ctx) {
        String path = ctx.path();
        Grasscutter.getLogger()
                .info("CN ma-cn-session request {} from: {}", path, Utils.address(ctx));
        try {
            com.google.gson.JsonObject obj =
                    JsonUtils.decode(ctx.body(), com.google.gson.JsonObject.class);
            String id = resolveCnSessionId(ctx, obj);
            String tok = resolveCnSessionToken(ctx, obj);

            if (path.endsWith("/verify") || path.endsWith("/getUserInfo")) {
                var req = new VerifySTokenRequestJson();
                req.mid = id;
                req.stoken = tok;
                sendMaPassportResponse(ctx, MaPassportAuthenticator.verifySToken(req, true));
            } else {
                sendMaPassportResponse(
                        ctx, MaPassportAuthenticator.verifyOrExchangeCnSession(id, tok));
            }
        } catch (Exception e) {
            Grasscutter.getLogger().error("Error in CN ma-cn-session handler: " + path, e);
            sendMaPassportResponse(
                    ctx,
                    MaPassportAuthenticator.createLoginErrorResponse(
                            MaPassportError.INTERNAL_ERROR));
        }
    }

    /**
     * Handles CN ma-cn-passport token exchange helpers (getLTokenBySToken /
     * getCookieAccountInfoBySToken).
     */
    private static void maCnTokenExchangeHandler(Context ctx) {
        String path = ctx.path();
        Grasscutter.getLogger()
                .info("CN ma-cn-passport token exchange {} from: {}", path, Utils.address(ctx));
        try {
            com.google.gson.JsonObject obj =
                    JsonUtils.decode(ctx.body(), com.google.gson.JsonObject.class);
            String id = resolveCnSessionId(ctx, obj);
            String tok = resolveCnSessionToken(ctx, obj);

            var verified = MaPassportAuthenticator.verifyOrExchangeCnSession(id, tok);
            if (verified.retcode != 0 || verified.data == null || verified.data.user_info == null) {
                sendMaPassportResponse(ctx, verified);
                return;
            }

            var rsp = new com.google.gson.JsonObject();
            rsp.addProperty("retcode", 0);
            rsp.addProperty("message", "OK");
            var data = new com.google.gson.JsonObject();
            if (path.endsWith("/getLTokenBySToken")) {
                data.addProperty("ltoken", verified.data.token.token);
            } else {
                data.addProperty("uid", verified.data.user_info.aid);
                data.addProperty("cookie_token", verified.data.token.token);
            }
            rsp.add("data", data);
            ctx.status(200);
            ctx.contentType(ContentType.APPLICATION_JSON);
            ctx.result(rsp.toString());
        } catch (Exception e) {
            Grasscutter.getLogger().error("Error in CN token exchange handler: " + path, e);
            sendMaPassportResponse(
                    ctx,
                    MaPassportAuthenticator.createLoginErrorResponse(
                            MaPassportError.INTERNAL_ERROR));
        }
    }

    @Override
    public void applyRoutes(RoutesConfig routes) {
        routes.post("/hk4e_global/mdk/shield/api/login", AuthenticationHandler::clientLogin);
        routes.post("/hk4e_global/mdk/shield/api/verify", AuthenticationHandler::tokenLogin);
        routes.post(
                "/hk4e_global/combo/granter/login/v2/login",
                AuthenticationHandler::sessionKeyLogin);
        routes.post(
                "/hk4e_global/account/ma-passport/api/appLoginByPassword",
                AuthenticationHandler::maPassportLogin);
        routes.post(
                "/hk4e_global/account/ma-passport/token/verifySToken",
                AuthenticationHandler::maPassportVerify);

        routes.post("/hk4e_cn/mdk/shield/api/login", AuthenticationHandler::clientLogin);
        routes.post("/hk4e_cn/mdk/shield/api/verify", AuthenticationHandler::tokenLogin);
        routes.post(
                "/hk4e_cn/combo/granter/login/v2/login", AuthenticationHandler::sessionKeyLogin);
        routes.post(
                "/hk4e_cn/account/ma-passport/api/appLoginByPassword",
                AuthenticationHandler::maPassportLogin);
        routes.post(
                "/hk4e_cn/account/ma-passport/token/verifySToken",
                AuthenticationHandler::maPassportVerify);
        routes.post(
                "/account/ma-cn-passport/app/loginByPassword",
                AuthenticationHandler::maPassportLogin);
        routes.post(
                "/account/ma-cn-passport/token/verifySToken",
                AuthenticationHandler::maPassportVerify);
        routes.post(
                "/account/ma-cn-passport/token/getLTokenBySToken",
                AuthenticationHandler::maCnTokenExchangeHandler);
        routes.post(
                "/account/ma-cn-passport/token/getCookieAccountInfoBySToken",
                AuthenticationHandler::maCnTokenExchangeHandler);
        routes.post(
                "/account/ma-cn-session/app/verify",
                AuthenticationHandler::maCnSessionHandler);
        routes.post(
                "/account/ma-cn-session/app/getUserInfo",
                AuthenticationHandler::maCnSessionHandler);
        routes.post(
                "/account/ma-cn-session/app/exchange",
                AuthenticationHandler::maCnSessionHandler);
        routes.post(
                "/account/ma-cn-session/app/getTokenByGameToken",
                AuthenticationHandler::maCnSessionHandler);
        routes.post(
                "/account/ma-cn-session/app/verifyGameToken",
                AuthenticationHandler::maCnSessionHandler);
        routes.post(
                "/account/ma-cn-session/app/logout",
                ctx -> {
                    ctx.contentType(ContentType.APPLICATION_JSON);
                    ctx.result("{\"retcode\":0,\"message\":\"OK\",\"data\":{}}");
                });
        routes.post(
                "/account/ma-cn-verifier/api/createActionTicketBySToken",
                ctx -> {
                    ctx.contentType(ContentType.APPLICATION_JSON);
                    ctx.result("{\"retcode\":0,\"message\":\"OK\",\"data\":{\"ticket\":\"\"}}");
                });
        routes.post(
                "/hk4e_cn/mdk/shield/api/actionTicket",
                ctx -> {
                    ctx.contentType(ContentType.APPLICATION_JSON);
                    ctx.result("{\"retcode\":0,\"message\":\"OK\",\"data\":{\"ticket\":\"\"}}");
                });
        routes.post(
                "/hk4e_cn/combo/granter/login/beforeVerify",
                ctx -> {
                    ctx.contentType(ContentType.APPLICATION_JSON);
                    ctx.result(
                            "{\"retcode\":0,\"message\":\"OK\",\"data\":{\"is_heartbeat_required\":false,\"is_realname_required\":false,\"is_guardian_required\":false}}");
                });
        routes.post(
                "/hk4e_cn/mdk/shield/api/loginByThirdparty",
                ctx ->
                        Grasscutter.getAuthenticationSystem()
                                .getOAuthAuthenticator()
                                .handleLogin(AuthenticationSystem.fromExternalRequest(ctx)));

        routes.get(
                "/authentication/type",
                ctx ->
                        ctx.result(
                                Grasscutter.getAuthenticationSystem().getClass().getSimpleName()));
        routes.post(
                "/authentication/login",
                ctx ->
                        Grasscutter.getAuthenticationSystem()
                                .getExternalAuthenticator()
                                .handleLogin(AuthenticationSystem.fromExternalRequest(ctx)));
        routes.post(
                "/authentication/register",
                ctx ->
                        Grasscutter.getAuthenticationSystem()
                                .getExternalAuthenticator()
                                .handleAccountCreation(
                                        AuthenticationSystem.fromExternalRequest(ctx)));
        routes.post(
                "/authentication/change_password",
                ctx ->
                        Grasscutter.getAuthenticationSystem()
                                .getExternalAuthenticator()
                                .handlePasswordReset(
                                        AuthenticationSystem.fromExternalRequest(ctx)));

        routes.post(
                "/hk4e_global/mdk/shield/api/loginByThirdparty",
                ctx ->
                        Grasscutter.getAuthenticationSystem()
                                .getOAuthAuthenticator()
                                .handleLogin(AuthenticationSystem.fromExternalRequest(ctx)));
        routes.get(
                "/authentication/openid/redirect",
                ctx ->
                        Grasscutter.getAuthenticationSystem()
                                .getOAuthAuthenticator()
                                .handleTokenProcess(AuthenticationSystem.fromExternalRequest(ctx)));
        routes.get(
                "/sdkFacebookLogin.html",
                ctx ->
                        Grasscutter.getAuthenticationSystem()
                                .getOAuthAuthenticator()
                                .handleRedirection(
                                        AuthenticationSystem.fromExternalRequest(ctx),
                                        ClientType.DESKTOP));
        routes.get(
                "/Api/twitter_login",
                ctx ->
                        Grasscutter.getAuthenticationSystem()
                                .getOAuthAuthenticator()
                                .handleRedirection(
                                        AuthenticationSystem.fromExternalRequest(ctx),
                                        ClientType.DESKTOP));
        routes.get(
                "/sdkTwitterLogin.html",
                ctx ->
                        Grasscutter.getAuthenticationSystem()
                                .getOAuthAuthenticator()
                                .handleRedirection(
                                        AuthenticationSystem.fromExternalRequest(ctx),
                                        ClientType.MOBILE));
    }
}

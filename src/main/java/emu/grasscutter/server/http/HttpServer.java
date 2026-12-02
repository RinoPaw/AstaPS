package emu.grasscutter.server.http;

import static emu.grasscutter.utils.lang.Language.translate;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.Grasscutter.ServerDebugMode;
import emu.grasscutter.utils.FileUtils;
import io.javalin.Javalin;
import io.javalin.config.RoutesConfig;
import io.javalin.http.ContentType;
import io.javalin.json.JavalinGson;
import java.io.*;
import java.util.Arrays;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.util.ssl.SslContextFactory;

public final class HttpServer {
    private final Javalin javalin;

    public HttpServer() {

        if (Grasscutter.getRunMode() == Grasscutter.ServerRunMode.GAME_ONLY) {
            this.javalin = null;
            return;
        }

        this.javalin =
                Javalin.create(config -> {

                    // Javalin 7 owns the Jetty server; the listening socket (including TLS) is
                    // supplied as a connector so the same bind/keystore logic still applies.
                    config.jetty.addConnector((server, httpConfiguration) -> {
                        var connector = createConnector(server);
                        connector.setPort(Grasscutter.getConfig().server.http.bindPort);
                        connector.setHost(Grasscutter.getConfig().server.http.bindAddress);
                        return connector;
                    });

                    if (Grasscutter.getConfig().server.http.encryption.useEncryption) config.bundledPlugins.enableSslRedirects();

                    if (Grasscutter.getConfig().server.http.policies.cors.enabled) {
                        var allowedOrigins = Grasscutter.getConfig().server.http.policies.cors.allowedOrigins;
                        config.bundledPlugins.enableCors(cors ->
                                cors.addRule(corsRule -> {
                                    if (allowedOrigins.length > 0) {
                                        if (Arrays.asList(allowedOrigins).contains("*"))
                                            corsRule.anyHost();
                                        else
                                            for (var origin : allowedOrigins)
                                                corsRule.allowHost(origin);
                                    } else corsRule.anyHost();
                                }));
                    }

                    if (Grasscutter.getConfig().server.dispatch.logRequests == ServerDebugMode.ALL)
                        config.bundledPlugins.enableDevLogging();

                    config.routes.exception(
                            Exception.class,
                            (exception, ctx) -> {
                                ctx.status(500)
                                        .result(
                                                "Internal server error. %s"
                                                        .formatted(exception.getMessage()));
                                Grasscutter.getLogger()
                                        .debug(
                                                "Exception thrown: " + exception.getMessage(),
                                                exception);
                            });

                    config.jsonMapper(new JavalinGson());
                });
    }

    private static ServerConnector createConnector(Server server) {
        if (!Grasscutter.getConfig().server.http.encryption.useEncryption) return new ServerConnector(server);

        var sslContextFactory = new SslContextFactory.Server();
        var keystoreFile = new File(Grasscutter.getConfig().server.http.encryption.keystore);

        if (!keystoreFile.exists()) {
            Grasscutter.getConfig().server.http.encryption.useEncryption = false;
            Grasscutter.getConfig().server.http.encryption.useInRouting = false;

            Grasscutter.getLogger().warn(translate("messages.dispatch.keystore.no_keystore_error"));
            return new ServerConnector(server);
        }

        try {
            sslContextFactory.setKeyStorePath(keystoreFile.getPath());
            sslContextFactory.setKeyStorePassword(Grasscutter.getConfig().server.http.encryption.keystorePassword);
        } catch (Exception ignored) {
            Grasscutter.getLogger().warn(translate("messages.dispatch.keystore.password_error"));

            try {
                sslContextFactory.setKeyStorePath(keystoreFile.getPath());
                sslContextFactory.setKeyStorePassword("123456");
                sslContextFactory.setSniRequired(false);

                Grasscutter.getLogger()
                        .warn(translate("messages.dispatch.keystore.default_password"));
            } catch (Exception exception) {
                Grasscutter.getLogger()
                        .warn(translate("messages.dispatch.keystore.general_error"), exception);
            }
        }

        return new ServerConnector(server, sslContextFactory);
    }

    public Javalin getHandle() {
        return this.javalin;
    }

    @SuppressWarnings("UnusedReturnValue")
    public HttpServer addRouter(Class<? extends Router> router, Object... args) {

        var types = new Class<?>[args.length];
        for (var argument : args) types[args.length - 1] = argument.getClass();

        try {
            var constructor = router.getDeclaredConstructor(types);
            var routerInstance = constructor.newInstance(args);
            // Javalin 7 keeps the router live, so plugins may still register routes here
            // even when they are enabled after the server has started.
            routerInstance.applyRoutes(this.javalin.unsafe.routes);
        } catch (Exception exception) {
            Grasscutter.getLogger().warn(translate("messages.dispatch.router_error"), exception);
        }
        return this;
    }

    public void start() throws UnsupportedEncodingException {

        if (Grasscutter.getConfig().server.http.bindAddress.isEmpty()) {
            this.javalin.start(Grasscutter.getConfig().server.http.bindPort);
        } else {
            this.javalin.start(Grasscutter.getConfig().server.http.bindAddress, Grasscutter.getConfig().server.http.bindPort);
        }

        Grasscutter.getLogger()
                .info(
                        translate(
                                "messages.dispatch.address_bind",
                                Grasscutter.getConfig().server.http.accessAddress,
                                this.javalin.port()));
    }

    public static class DefaultRequestRouter implements Router {
        @Override
        public void applyRoutes(RoutesConfig routes) {
            routes.get(
                    "/",
                    ctx -> {
                        File file = new File(Grasscutter.getConfig().server.http.files.indexFile);
                        if (!file.exists()) {
                            ctx.contentType(ContentType.TEXT_HTML);
                            ctx.result(
                                    """
                                    <!DOCTYPE html>
                                    <html>
                                        <head>
                                            <meta charset="utf8">
                                        </head>
                                        <body>%s</body>
                                    </html>
                                    """
                                            .formatted(translate("messages.status.welcome")));
                        } else {
                            var filePath = file.getPath();
                            ContentType fromExtension =
                                    ContentType.contentTypeByExtension(
                                            filePath.substring(filePath.lastIndexOf(".") + 1));
                            ctx.contentType(
                                    fromExtension != null ? fromExtension : ContentType.TEXT_HTML);
                            ctx.result(FileUtils.read(filePath));
                        }
                    });
        }
    }

    public static class UnhandledRequestRouter implements Router {
        @Override
        public void applyRoutes(RoutesConfig routes) {
            routes.error(
                    404,
                    ctx -> {
                        ctx.status(200);
                        ctx.contentType(ContentType.APPLICATION_JSON);
                        ctx.result("{\"retcode\":0,\"message\":\"OK\",\"data\":{}}");
                    });
        }
    }
}

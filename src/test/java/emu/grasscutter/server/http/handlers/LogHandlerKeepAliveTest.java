package emu.grasscutter.server.http.handlers;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.server.http.HttpServer.UnhandledRequestRouter;
import io.javalin.Javalin;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class LogHandlerKeepAliveTest {

    @Test
    @DisplayName("Log and crash upload bursts drain bodies and reuse a single HTTP/1.1 keep-alive socket")
    void logAndCrashUploadsKeepConnectionAliveAcrossLargeBurst() throws Exception {
        Javalin app =
                Javalin.create(
                        config -> {
                            new LogHandler().applyRoutes(config.routes);
                            new GenericHandler().applyRoutes(config.routes);
                            new UnhandledRequestRouter().applyRoutes(config.routes);
                        });
        app.start("127.0.0.1", 0);

        try (Socket socket = new Socket("127.0.0.1", app.port())) {
            socket.setSoTimeout(5000);
            OutputStream out = socket.getOutputStream();
            BufferedInputStream in = new BufferedInputStream(socket.getInputStream());

            byte[] payload = new byte[64 * 1024];
            Arrays.fill(payload, (byte) 'x');

            String[] paths = {
                "/log",
                "/crash/dataUpload",
                "/log",
                "/crash/dataUpload",
                "/ys_custom/dataUpload",
                "/client/event/dataUpload",
                "/log/batch",
                "/common/h5log/log/batch",
                "/perf/dataUpload",
                "/sdk/dataUpload",
                "/unmapped/telemetry/upload"
            };

            for (int round = 0; round < 2; round++) {
                for (String path : paths) {
                    String requestHeaders =
                            "POST "
                                    + path
                                    + " HTTP/1.1\r\n"
                                    + "Host: 127.0.0.1:"
                                    + app.port()
                                    + "\r\n"
                                    + "Content-Type: application/json\r\n"
                                    + "Connection: keep-alive\r\n"
                                    + "Content-Length: "
                                    + payload.length
                                    + "\r\n\r\n";
                    out.write(requestHeaders.getBytes(StandardCharsets.US_ASCII));
                    out.write(payload);
                    out.flush();

                    HttpResponse rsp = readHttpResponse(in);
                    assertEquals(200, rsp.statusCode, "Unexpected status for " + path);
                    String connectionHeader = rsp.headers.getOrDefault("connection", "");
                    assertFalse(
                            connectionHeader.toLowerCase().contains("close"),
                            "Server forced Connection: close on " + path + " (round " + round + ")");
                    String contentType = rsp.headers.getOrDefault("content-type", "");
                    assertTrue(
                            contentType.toLowerCase().contains("application/json"),
                            "Expected JSON Content-Type for " + path + ", got: " + contentType);
                    assertTrue(
                            rsp.body.contains("\"code\":0"),
                            "Expected code=0 JSON body for " + path + ", got: " + rsp.body);
                }
            }
        } finally {
            app.stop();
        }
    }

    @Test
    @DisplayName("Diagnostic snippet decoder handles plain text, control characters, and gzip payloads")
    void diagnosticSnippetDecodesPlainAndGzipPayloads() throws Exception {
        String plain = "NullReferenceException:\r\n\tat MoleMole.CombatHelper.Tick()\u0007";
        assertEquals(
                "NullReferenceException:   at MoleMole.CombatHelper.Tick()",
                LogHandler.decodeDebugSnippet(plain.getBytes(StandardCharsets.UTF_8), null));

        ByteArrayOutputStream gzOut = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(gzOut)) {
            gzip.write("{\"msg\":\"combat error\"}\n".getBytes(StandardCharsets.UTF_8));
        }
        assertEquals(
                "{\"msg\":\"combat error\"}",
                LogHandler.decodeDebugSnippet(gzOut.toByteArray(), "gzip"));
        assertEquals(
                "{\"msg\":\"combat error\"}",
                LogHandler.decodeDebugSnippet(gzOut.toByteArray(), null));
    }

    @Test
    @DisplayName("Telemetry upload burst detection triggers a rate-limited warning sample")
    void uploadBurstDetectionTriggersAndRateLimits() {
        LogHandler.resetBurstCountersForTest();
        try {
            long t0 = 1_000_000_000L;
            for (int i = 0; i < 9; i++) {
                assertEquals(0L, LogHandler.recordUploadAndCheckBurst(t0 + i * 1_000_000L));
            }
            // 10th upload within 5s trips the burst warning threshold
            assertEquals(10L, LogHandler.recordUploadAndCheckBurst(t0 + 10_000_000L));
            // Immediate subsequent uploads inside the 30s cooldown are suppressed
            assertEquals(0L, LogHandler.recordUploadAndCheckBurst(t0 + 20_000_000L));
            assertEquals(0L, LogHandler.recordUploadAndCheckBurst(t0 + 5_000_000_000L));
            // After the 30s cooldown, a new burst triggers again
            long t2 = t0 + 35_000_000_000L;
            for (int i = 0; i < 9; i++) {
                assertEquals(0L, LogHandler.recordUploadAndCheckBurst(t2 + i * 1_000_000L));
            }
            assertEquals(10L, LogHandler.recordUploadAndCheckBurst(t2 + 10_000_000L));
        } finally {
            LogHandler.resetBurstCountersForTest();
        }
    }

    private static HttpResponse readHttpResponse(InputStream in) throws IOException {
        String statusLine = readLine(in);
        assertNotNull(statusLine, "Connection closed prematurely by server");
        String[] parts = statusLine.split(" ");
        assertTrue(parts.length >= 2, "Malformed HTTP status line: " + statusLine);
        int statusCode = Integer.parseInt(parts[1]);

        Map<String, String> headers = new LinkedHashMap<>();
        String line;
        while ((line = readLine(in)) != null && !line.isEmpty()) {
            int colon = line.indexOf(':');
            if (colon > 0) {
                headers.put(
                        line.substring(0, colon).trim().toLowerCase(),
                        line.substring(colon + 1).trim());
            }
        }

        int contentLength = Integer.parseInt(headers.getOrDefault("content-length", "0"));
        byte[] bodyBytes = in.readNBytes(contentLength);
        assertEquals(contentLength, bodyBytes.length, "Truncated HTTP response body");
        return new HttpResponse(
                statusCode, headers, new String(bodyBytes, StandardCharsets.UTF_8));
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int prev = -1;
        int cur;
        while ((cur = in.read()) != -1) {
            if (cur == '\n') {
                byte[] bytes = buf.toByteArray();
                int len = bytes.length;
                if (len > 0 && bytes[len - 1] == '\r') {
                    len--;
                }
                return new String(bytes, 0, len, StandardCharsets.US_ASCII);
            }
            buf.write(cur);
            prev = cur;
        }
        if (prev == -1 && buf.size() == 0) {
            return null;
        }
        return buf.toString(StandardCharsets.US_ASCII);
    }

    private record HttpResponse(int statusCode, Map<String, String> headers, String body) {}
}

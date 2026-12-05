package emu.grasscutter.server.http.console;

import emu.grasscutter.Grasscutter;
import emu.grasscutter.command.CommandMap.TargetSession;
import emu.grasscutter.config.ConfigContainer.WebConsole;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;

/** Password check, session tokens, and a lockout for repeated wrong passwords from one address. */
final class WebConsoleAuth {
    private static final int MAX_FAILURES = 5;
    private static final long LOCKOUT_MILLIS = 10 * 60 * 1000L;
    private static final SecureRandom RANDOM = new SecureRandom();

    private record Failures(int count, long since) {}

    private static final class Session {
        private final long expiresAt;
        private final TargetSession target = new TargetSession();
        private CompletableFuture<Void> tail = CompletableFuture.completedFuture(null);

        private Session(long expiresAt) {
            this.expiresAt = expiresAt;
        }

        private <T> CompletionStage<T> enqueue(Supplier<CompletionStage<T>> command) {
            var next = new CompletableFuture<Void>();
            final CompletableFuture<Void> previous;
            synchronized (this) {
                previous = tail;
                tail = next;
            }
            var result = previous.thenComposeAsync(ignored -> command.get(), Grasscutter.getThreadPool());
            result.whenComplete((ignored, failure) -> next.complete(null));
            return result.minimalCompletionStage();
        }
    }

    private final WebConsole options;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final Map<String, Failures> failures = new ConcurrentHashMap<>();

    WebConsoleAuth(WebConsole options) {
        this.options = options;
    }

    static String randomToken(int bytes) {
        var buffer = new byte[bytes];
        RANDOM.nextBytes(buffer);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buffer);
    }

    boolean isLockedOut(String address) {
        var entry = failures.get(address);
        if (entry == null) return false;
        if (System.currentTimeMillis() - entry.since() > LOCKOUT_MILLIS) {
            failures.remove(address);
            return false;
        }
        return entry.count() >= MAX_FAILURES;
    }

    /** Returns a new session token, or null when the password is wrong. */
    String login(String address, String password) {
        var configuredPassword = options.effectivePassword();
        if (!options.enabled || configuredPassword == null) return null;

        var expected = configuredPassword.getBytes(StandardCharsets.UTF_8);
        var given = (password == null ? "" : password).getBytes(StandardCharsets.UTF_8);
        if (expected.length == 0 || !MessageDigest.isEqual(expected, given)) {
            failures.merge(
                    address,
                    new Failures(1, System.currentTimeMillis()),
                    (old, one) -> new Failures(old.count() + 1, old.since()));
            return null;
        }

        failures.remove(address);
        var token = randomToken(32);
        long now = System.currentTimeMillis();
        sessions.entrySet().removeIf(entry -> now > entry.getValue().expiresAt);
        sessions.put(token, new Session(now + options.sessionHours * 3_600_000L));
        return token;
    }

    boolean isValid(String token) {
        return session(token) != null;
    }

    <T> CompletionStage<Optional<T>> runCommand(
            String token, Function<TargetSession, CompletionStage<T>> command) {
        var session = session(token);
        if (session == null) return CompletableFuture.completedFuture(Optional.empty());
        return session.enqueue(() -> {
            if (session(token) != session) return CompletableFuture.completedFuture(Optional.empty());
            return command.apply(session.target).thenApply(Optional::of);
        });
    }

    private Session session(String token) {
        if (!options.enabled || options.effectivePassword() == null || token == null) return null;
        var session = sessions.get(token);
        if (session == null) return null;
        if (System.currentTimeMillis() > session.expiresAt) {
            sessions.remove(token, session);
            return null;
        }
        return session;
    }

    void logout(String token) {
        if (token != null) sessions.remove(token);
    }
}

package emu.grasscutter.scripts;

import emu.grasscutter.Grasscutter;
import java.util.ArrayDeque;
import java.util.function.Consumer;

/** One-shot scene script initialization outcome. A late subscriber sees the same result. */
final class SceneScriptInitGate {
    private final ArrayDeque<Consumer<Boolean>> waiting = new ArrayDeque<>();
    private Boolean outcome;
    private boolean draining;

    void complete(boolean initialized) {
        synchronized (this) {
            if (outcome != null) return;
            outcome = initialized;
            draining = true;
        }
        drain(initialized);
    }

    void whenComplete(Consumer<Boolean> callback) {
        final boolean initialized;
        synchronized (this) {
            waiting.addLast(callback);
            if (outcome == null || draining) return;
            draining = true;
            initialized = outcome;
        }
        drain(initialized);
    }

    private void drain(boolean initialized) {
        while (true) {
            final Consumer<Boolean> callback;
            synchronized (this) {
                callback = waiting.pollFirst();
                if (callback == null) {
                    draining = false;
                    return;
                }
            }
            try {
                callback.accept(initialized);
            } catch (Throwable failure) {
                Grasscutter.getLogger().error("Scene script initialization callback failed", failure);
            }
        }
    }
}

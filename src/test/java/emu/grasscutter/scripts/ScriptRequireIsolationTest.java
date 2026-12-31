package emu.grasscutter.scripts;

import static org.junit.jupiter.api.Assertions.*;

import emu.grasscutter.ServerResourceFixture;
import emu.grasscutter.utils.FileUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.script.Bindings;
import javax.script.CompiledScript;
import javax.script.ScriptException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.ZeroArgFunction;

@ExtendWith(ServerResourceFixture.class)
final class ScriptRequireIsolationTest {
    @TempDir Path temp;

    @BeforeAll
    static void initialize() throws Exception {
        ScriptLoader.init();
    }

    private CompiledScript compile(String name, String source) throws Exception {
        Path path = Files.writeString(temp.resolve(name + ".lua"), source);
        var script = ScriptLoader.getScript(path.toString(), true);
        assertNotNull(script);
        return script;
    }

    private static Bindings group(int marker) {
        var bindings = ScriptLoader.getEngine().createBindings();
        bindings.put("marker", LuaValue.valueOf(marker));
        return bindings;
    }

    // Only the synthetic modules use the configured Common search path.
    private record Module(Path path) implements AutoCloseable {
        static Module write(String source) throws Exception {
            Path common = Files.createDirectories(FileUtils.getScriptPath("Common"));
            Path path = Files.createTempFile(common, "require-test-", ".lua");
            return new Module(Files.writeString(path, source));
        }

        String call() {
            return "require('" + path.getFileName().toString().replace(".lua", "") + "')";
        }

        @Override
        public void close() throws Exception {
            Files.deleteIfExists(path);
        }
    }

    @Test
    void nestedRequireKeepsTheNextModuleInTheSameGroup() throws Exception {
        try (var inner = Module.write("inside = marker");
                var outer = Module.write(inner.call());
                var next = Module.write("after = marker")) {
            var script = compile("group", outer.call() + "\n" + next.call());
            var bindings = group(15);
            ScriptLoader.eval(script, bindings);
            assertEquals(LuaValue.valueOf(15), bindings.get("inside"));
            assertEquals(LuaValue.valueOf(15), bindings.get("after"));
        }
    }

    @Test
    void delayedCallbackUsesItsDefiningGroupEvenAfterAnotherScriptFails() throws Exception {
        try (var module = Module.write("seen = marker")) {
            var owner = group(11);
            ScriptLoader.eval(compile("owner", "function later() " + module.call() + " end"), owner);
            var other = group(22);
            var broken = compile("broken", "error('failed while loading')");
            assertThrows(ScriptException.class, () -> ScriptLoader.eval(broken, other));
            ((LuaValue) owner.get("later")).call();
            assertEquals(LuaValue.valueOf(11), owner.get("seen"));
            assertNull(other.get("seen"));
        }
    }

    @Test
    void cachedScriptKeepsBindingsWhenAnotherEvaluationFinishesMidCall() throws Exception {
        try (var module = Module.write("seen = marker");
                var worker = Executors.newSingleThreadExecutor()) {
            var script = compile("shared", "if pause then pause() end\n" + module.call());
            var first = group(1);
            var second = group(2);
            var entered = new CountDownLatch(1);
            var resume = new CountDownLatch(1);
            first.put("pause", new ZeroArgFunction() {
                @Override
                public LuaValue call() {
                    entered.countDown();
                    try {
                        assertTrue(resume.await(10, TimeUnit.SECONDS));
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new AssertionError(interrupted);
                    }
                    return LuaValue.NONE;
                }
            });
            var pending = worker.submit(() -> ScriptLoader.eval(script, first));
            try {
                assertTrue(entered.await(10, TimeUnit.SECONDS));
                ScriptLoader.eval(script, second);
            } finally {
                resume.countDown();
            }
            pending.get(10, TimeUnit.SECONDS);
            assertEquals(LuaValue.valueOf(1), first.get("seen"));
            assertEquals(LuaValue.valueOf(2), second.get("seen"));
        }
    }

    @Test
    void stripsOnlyTheFileBomBeforeCompilingOrInlining() throws Exception {
        var path = Files.writeString(temp.resolve("bom.lua"), "\uFEFFresult = 'a\uFEFFb'");
        assertEquals("result = 'a\uFEFFb'", ScriptLoader.readScript(path.toString(), true));
    }
}

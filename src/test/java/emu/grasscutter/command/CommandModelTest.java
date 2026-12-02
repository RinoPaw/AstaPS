package emu.grasscutter.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.reflections.Reflections;
import picocli.CommandLine;

public final class CommandModelTest {
    @Test
    @DisplayName("every built-in command has a valid unique registration")
    public void everyCommandRegistersWithoutNameCollisions() {
        var failures = new ArrayList<String>();
        var handlers = new ArrayList<CommandHandler>();
        var commandMap = new CommandMap(false);

        for (Class<?> commandType : getCommandTypes()) {
            try {
                Object instance = commandType.getDeclaredConstructor().newInstance();
                if (instance instanceof CommandHandler handler) {
                    handlers.add(handler);
                } else {
                    failures.add(commandType.getName() + ": does not implement CommandHandler");
                }
            } catch (Throwable failure) {
                failures.add(commandType.getName() + ": " + failure);
            }
        }

        if (failures.isEmpty()) {
            try {
                commandMap.registerCommands(handlers);
            } catch (Throwable failure) {
                failures.add("batch registration: " + failure);
            }
        }

        assertTrue(
                failures.isEmpty(),
                () -> "Invalid command registry entries:\n" + String.join("\n", failures));
    }

    @Test
    void everyRegistrationAndAliasResolvesToTheSameCallableTree()
            throws ReflectiveOperationException {
        var commandMap = new CommandMap(false);
        var handlers = new ArrayList<CommandHandler>();
        for (Class<?> commandType : getCommandTypes()) {
            handlers.add((CommandHandler) commandType.getDeclaredConstructor().newInstance());
        }
        commandMap.registerCommands(handlers);

        var annotations = commandMap.getAnnotations();
        var routes = commandMap.getCommandLine().getSubcommands();
        int registeredNames = 0;
        var failures = new ArrayList<String>();
        for (CommandHandler handler : handlers) {
            Command annotation = handler.getClass().getAnnotation(Command.class);
            String label = annotation.label().toLowerCase(Locale.ROOT);
            registeredNames += 1 + annotation.aliases().length;

            CommandLine route = routes.get(label);
            assertNotNull(route, label);
            assertEquals(label, route.getCommandName());
            assertSame(handler, commandMap.getHandler(label), label);
            assertSame(handler, commandMap.getHandler(label.toUpperCase(Locale.ROOT)), label);
            assertEquals(annotation, annotations.get(label), label);
            collectNonCallableCommands(route, label, failures);

            for (String alias : annotation.aliases()) {
                String normalized = alias.toLowerCase(Locale.ROOT);
                assertSame(handler, commandMap.getHandler(normalized), normalized);
                assertSame(
                        handler,
                        commandMap.getHandler(normalized.toUpperCase(Locale.ROOT)),
                        normalized);
                assertSame(route, routes.get(normalized), normalized);
                assertEquals(annotation, annotations.get(normalized), normalized);
            }
        }

        assertEquals(handlers.size(), commandMap.getHandlers().size());
        assertEquals(registeredNames, annotations.size());
        assertEquals(registeredNames, routes.size());
        assertTrue(
                failures.isEmpty(),
                () ->
                        "Command nodes without Callable<Integer> status propagation:\n"
                                + String.join("\n", failures));
    }

    private static void collectNonCallableCommands(
            CommandLine commandLine, String path, ArrayList<String> failures) {
        if (!(commandLine.getCommand() instanceof Callable<?>)) {
            failures.add(path + ": " + commandLine.getCommand().getClass().getName());
        }
        commandLine.getSubcommands().values().stream()
                .distinct()
                .forEach(child ->
                        collectNonCallableCommands(
                                child, path + " " + child.getCommandName(), failures));
    }

    private static ArrayList<Class<?>> getCommandTypes() {
        var reflections = new Reflections("emu.grasscutter.command.commands");
        var commandTypes = new ArrayList<>(reflections.getTypesAnnotatedWith(Command.class));
        commandTypes.sort(Comparator.comparing(Class::getName));
        return commandTypes;
    }
}

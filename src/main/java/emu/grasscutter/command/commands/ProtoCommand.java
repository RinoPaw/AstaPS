package emu.grasscutter.command.commands;

import emu.grasscutter.Grasscutter;

import emu.grasscutter.Grasscutter.ServerDebugMode;
import emu.grasscutter.command.Command;
import emu.grasscutter.command.CommandHandler;
import emu.grasscutter.command.CommandOutput;
import emu.grasscutter.game.player.Player;
import emu.grasscutter.net.packet.PacketOpcodesUtils;
import emu.grasscutter.net.packet.ProtoFieldNumberOverrides;
import com.google.protobuf.Descriptors;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import picocli.CommandLine;
import picocli.CommandLine.Parameters;

@Command(
        label = "proto",
        permission = "grasscutter.command.debug",
        targetRequirement = Command.TargetRequirement.NONE)
public final class ProtoCommand implements CommandHandler {
    @Override
    public CommandLine createCommandLine(Player sender, Player targetPlayer) {
        var commandLine = new CommandLine(new Root(sender));
        commandLine.addSubcommand("mode", new Mode(sender));
        commandLine.addSubcommand("payload", new Payload(sender));
        commandLine.addSubcommand("raw", new Raw(sender));
        commandLine.addSubcommand("loops", new Loops(sender));
        commandLine.addSubcommand("whitelist", new Whitelist(sender));
        commandLine.addSubcommand("blacklist", new Blacklist(sender));
        commandLine.addSubcommand("info", new Info(sender));
        commandLine.addSubcommand("field", new Field(sender));
        return commandLine;
    }

    private static void showStatus(Player sender) {
        CommandOutput.sendMessage(sender, "Proto logging mode: " + Grasscutter.getConfig().server.game.logPackets);
        CommandOutput.sendMessage(sender, "Payload logging: " + (Grasscutter.getConfig().server.game.isShowPacketPayload ? "on" : "off"));
        CommandOutput.sendMessage(sender, "Raw field logging: " + (Grasscutter.getConfig().server.game.isShowPacketRawFields ? "on" : "off"));
        CommandOutput.sendMessage(sender, "Loop packet logging: " + (Grasscutter.getConfig().server.game.isShowLoopPackets ? "on" : "off"));
        CommandOutput.sendMessage(sender, "Whitelist: " + new TreeSet<>(currentWhitelist()));
        CommandOutput.sendMessage(sender, "Blacklist: " + new TreeSet<>(currentBlacklist()));
        var fieldOverrides = ProtoFieldNumberOverrides.listFieldNumbers();
        CommandOutput.sendMessage(sender, "Proto field overrides: "
                + (fieldOverrides.isEmpty() ? "none" : String.join(", ", fieldOverrides)));
        CommandOutput.sendMessage(sender, "Changes apply immediately and are not saved to config.json.");
    }

    private static Set<Integer> currentWhitelist() {
        return Grasscutter.getConfig().server.debugWhitelist == null ? Set.of() : Grasscutter.getConfig().server.debugWhitelist;
    }

    private static Set<Integer> currentBlacklist() {
        return Grasscutter.getConfig().server.debugBlacklist == null ? Set.of() : Grasscutter.getConfig().server.debugBlacklist;
    }

    private static void report(Player sender, String message) {
        CommandOutput.sendMessage(sender, message);
    }

    static String formatProtoInfo(String selector) {
        String input = selector.strip();
        Integer opcode = parseOpcode(input);
        String messageName;
        String opcodeLabel;
        if (opcode != null) {
            opcodeLabel = opcode.toString();
            messageName = PacketOpcodesUtils.getOpcodeName(opcode);
        } else {
            opcode = PacketOpcodesUtils.getOpcode(input);
            opcodeLabel = opcode >= 0 ? opcode.toString() : "UNKNOWN";
            messageName = input;
        }

        var output = new StringBuilder()
                .append("Opcode: ").append(opcodeLabel)
                .append("\nName: ").append(messageName);
        var descriptor = ProtoFieldNumberOverrides.findMessageDescriptor(messageName);
        if (descriptor == null) {
            return output.append("\nStructure: unavailable (no protobuf definition found for ")
                    .append(messageName).append(").").toString();
        }

        output.append("\nmessage ").append(descriptor.getName()).append(" {");
        for (var field : descriptor.getFields()) {
            output.append("\n  ");
            if (field.isRepeated() && !field.isMapField()) {
                output.append("repeated ");
            }
            output.append(fieldType(field)).append(' ')
                    .append(field.getName()).append(" = ")
                    .append(field.getNumber()).append(';');
        }
        return output.append("\n}").toString();
    }

    private static Integer parseOpcode(String input) {
        try {
            return Integer.valueOf(input);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static String fieldType(Descriptors.FieldDescriptor field) {
        if (field.isMapField()) {
            var key = field.getMessageType().findFieldByNumber(1);
            var value = field.getMessageType().findFieldByNumber(2);
            return "map<" + scalarType(key) + ", " + scalarType(value) + ">";
        }
        return scalarType(field);
    }

    private static String scalarType(Descriptors.FieldDescriptor field) {
        return switch (field.getType()) {
            case MESSAGE, GROUP -> field.getMessageType().getName();
            case ENUM -> field.getEnumType().getName();
            default -> field.getType().name().toLowerCase(java.util.Locale.ROOT);
        };
    }

    @CommandLine.Command(name = "info", description = "Show the opcode name and protobuf structure.")
    private static final class Info implements Callable<Integer> {
        private final Player sender;

        @Parameters(index = "0", paramLabel = "<opcode|name>")
        private String selector;

        private Info(Player sender) {
            this.sender = sender;
        }

        @Override
        public Integer call() {
            report(sender, formatProtoInfo(selector));
            return 0;
        }
    }

    @CommandLine.Command(
            name = "field",
            description = "Set, reset, or list runtime protobuf field-number overrides. Use "
                    + "<source.proto:Message.Nested> for nested messages.")
    private static final class Field implements Callable<Integer> {
        private final Player sender;

        @Parameters(index = "0", arity = "0..1", paramLabel = "<message|source.proto:message|list>")
        private String message;

        @Parameters(index = "1", arity = "0..1", paramLabel = "[field]")
        private String field;

        @Parameters(index = "2", arity = "0..1", paramLabel = "[number|reset]")
        private String value;

        private Field(Player sender) {
            this.sender = sender;
        }

        @Override
        public Integer call() {
            if (message == null || message.equalsIgnoreCase("list")) {
                if (field != null || value != null) {
                    report(sender, "Usage: proto field <message|source.proto:Message.Nested> <field> "
                            + "<number|reset>, or proto field list.");
                    return 1;
                }
                var active = ProtoFieldNumberOverrides.listFieldNumbers();
                report(sender, active.isEmpty() ? "No runtime protobuf field overrides."
                        : "Runtime protobuf field overrides: " + String.join(", ", active));
                return 0;
            }

            if (field == null || value == null) {
                report(sender, "Usage: proto field <message|source.proto:Message.Nested> <field> "
                        + "<number|reset>, or proto field list.");
                return 1;
            }

            var descriptor = ProtoFieldNumberOverrides.findMessageDescriptor(message);
            if (descriptor == null) {
                report(sender, "No generated protobuf message found for " + message + ".");
                return 1;
            }
            if (descriptor.findFieldByName(field) == null) {
                report(sender, "No field named " + field + " in " + message + ".");
                return 1;
            }

            if (value.equalsIgnoreCase("reset")) {
                boolean removed = ProtoFieldNumberOverrides.clearFieldNumber(descriptor, field);
                report(sender, removed
                        ? "Reset " + message + "." + field + " to its generated field number."
                        : message + "." + field + " has no runtime override.");
                return 0;
            }

            final int newNumber;
            try {
                newNumber = Integer.parseInt(value);
            } catch (NumberFormatException exception) {
                report(sender, "Expected a positive field number or reset.");
                return 1;
            }

            try {
                ProtoFieldNumberOverrides.setFieldNumber(descriptor, field, newNumber);
                report(sender, message + "." + field + " now uses field number " + newNumber
                        + " at packet boundaries (runtime only).");
            } catch (IllegalArgumentException exception) {
                report(sender, "Could not set " + message + "." + field + ": " + exception.getMessage());
                return 1;
            }
            return 0;
        }
    }

    @CommandLine.Command(name = "proto", description = "Show the current runtime packet logging settings.")
    private static final class Root implements Callable<Integer> {
        private final Player sender;

        private Root(Player sender) {
            this.sender = sender;
        }

        @Override
        public Integer call() {
            showStatus(sender);
            return 0;
        }
    }

    @CommandLine.Command(name = "mode", description = "Set packet logging mode: none, all, missing, whitelist, or blacklist.")
    private static final class Mode implements Callable<Integer> {
        private final Player sender;

        @Parameters(index = "0", paramLabel = "<mode>")
        private String mode;

        private Mode(Player sender) {
            this.sender = sender;
        }

        @Override
        public Integer call() {
            ServerDebugMode selected = switch (mode.toLowerCase(java.util.Locale.ROOT)) {
                case "none" -> ServerDebugMode.NONE;
                case "all" -> ServerDebugMode.ALL;
                case "missing" -> ServerDebugMode.MISSING;
                case "whitelist" -> ServerDebugMode.WHITELIST;
                case "blacklist" -> ServerDebugMode.BLACKLIST;
                default -> null;
            };
            if (selected == null) {
                report(sender, "Unknown packet logging mode. Use none, all, missing, whitelist, or blacklist.");
                return 1;
            }
            Grasscutter.getConfig().server.game.logPackets = selected;
            report(sender, "Packet logging mode set to " + Grasscutter.getConfig().server.game.logPackets + ".");
            return 0;
        }
    }

    @CommandLine.Command(name = "payload", description = "Enable or disable decoded packet content logging.")
    private static final class Payload implements Callable<Integer> {
        private final Player sender;

        @Parameters(index = "0", paramLabel = "<on|off>")
        private String value;

        private Payload(Player sender) {
            this.sender = sender;
        }

        @Override
        public Integer call() {
            Boolean enabled = parseToggle(value);
            if (enabled == null) {
                report(sender, "Expected on or off.");
                return 1;
            }
            Grasscutter.getConfig().server.game.isShowPacketPayload = enabled;
            report(sender, "Decoded packet content logging " + (enabled ? "enabled." : "disabled."));
            return 0;
        }
    }

    @CommandLine.Command(name = "raw", description = "Enable or disable raw protobuf field logging alongside decoded content.")
    private static final class Raw implements Callable<Integer> {
        private final Player sender;

        @Parameters(index = "0", paramLabel = "<on|off>")
        private String value;

        private Raw(Player sender) {
            this.sender = sender;
        }

        @Override
        public Integer call() {
            Boolean enabled = parseToggle(value);
            if (enabled == null) {
                report(sender, "Expected on or off.");
                return 1;
            }
            Grasscutter.getConfig().server.game.isShowPacketRawFields = enabled;
            report(sender, "Raw protobuf field logging " + (enabled ? "enabled." : "disabled.")
                    + " It is shown only when payload logging is enabled.");
            return 0;
        }
    }

    @CommandLine.Command(name = "loops", description = "Enable or disable logging of loop packets.")
    private static final class Loops implements Callable<Integer> {
        private final Player sender;

        @Parameters(index = "0", paramLabel = "<on|off>")
        private String value;

        private Loops(Player sender) {
            this.sender = sender;
        }

        @Override
        public Integer call() {
            Boolean enabled = parseToggle(value);
            if (enabled == null) {
                report(sender, "Expected on or off.");
                return 1;
            }
            Grasscutter.getConfig().server.game.isShowLoopPackets = enabled;
            report(sender, "Loop packet logging " + (enabled ? "enabled." : "disabled."));
            return 0;
        }
    }

    private abstract static class OpcodeFilter implements Callable<Integer> {
        private final Player sender;
        private final boolean whitelist;

        @Parameters(index = "0", paramLabel = "<add|remove|clear>")
        private String action;

        @Parameters(index = "1", arity = "0..*", paramLabel = "[opcode...]")
        private List<Integer> opcodes = new ArrayList<>();

        private OpcodeFilter(Player sender, boolean whitelist) {
            this.sender = sender;
            this.whitelist = whitelist;
        }

        @Override
        public Integer call() {
            String normalizedAction = action.toLowerCase(java.util.Locale.ROOT);
            if (!normalizedAction.equals("add")
                    && !normalizedAction.equals("remove")
                    && !normalizedAction.equals("clear")) {
                report(sender, "Expected add, remove, or clear.");
                return 1;
            }

            Set<Integer> configured = whitelist ? currentWhitelist() : currentBlacklist();
            var updated = new TreeSet<>(configured);
            if (normalizedAction.equals("clear")) {
                if (!opcodes.isEmpty()) {
                    report(sender, "Clear does not accept opcodes.");
                    return 1;
                }
                updated.clear();
            } else {
                if (opcodes.isEmpty()) {
                    report(sender, "At least one opcode is required for add or remove.");
                    return 1;
                }
                for (int opcode : opcodes) {
                    if (opcode <= 0) {
                        report(sender, "Opcode must be a positive integer.");
                        return 1;
                    }
                }

                for (int opcode : opcodes) {
                    if (normalizedAction.equals("add")) {
                        updated.add(opcode);
                    } else {
                        updated.remove(opcode);
                    }
                }
            }

            if (whitelist) {
                Grasscutter.getConfig().server.debugWhitelist = Set.copyOf(updated);
            } else {
                Grasscutter.getConfig().server.debugBlacklist = Set.copyOf(updated);
            }

            String filterName = whitelist ? "Whitelist" : "Blacklist";
            if (normalizedAction.equals("clear")) {
                report(sender, configured.isEmpty()
                        ? filterName + " was already empty."
                        : filterName + " cleared.");
            } else {
                report(sender, configured.equals(updated)
                        ? filterName + " already had no change for opcodes " + opcodes + "."
                        : filterName + (normalizedAction.equals("add") ? " added " : " removed ") + opcodes + ".");
            }
            return 0;
        }
    }

    @CommandLine.Command(name = "whitelist", description = "Add, remove, or clear packet whitelist opcodes.")
    private static final class Whitelist extends OpcodeFilter {
        private Whitelist(Player sender) {
            super(sender, true);
        }
    }

    @CommandLine.Command(name = "blacklist", description = "Add, remove, or clear packet blacklist opcodes.")
    private static final class Blacklist extends OpcodeFilter {
        private Blacklist(Player sender) {
            super(sender, false);
        }
    }

    private static Boolean parseToggle(String value) {
        return switch (value.toLowerCase(java.util.Locale.ROOT)) {
            case "on" -> true;
            case "off" -> false;
            default -> null;
        };
    }
}

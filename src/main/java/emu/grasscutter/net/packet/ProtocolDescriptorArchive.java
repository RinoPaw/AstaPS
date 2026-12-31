package emu.grasscutter.net.packet;

import com.google.protobuf.DescriptorProtos.FileDescriptorProto;
import com.google.protobuf.DescriptorProtos.FileDescriptorSet;
import com.google.protobuf.Descriptors.DescriptorValidationException;
import com.google.protobuf.Descriptors.FileDescriptor;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Protocol structures used by diagnostics when a generated Java class is not needed. */
final class ProtocolDescriptorArchive {
    private ProtocolDescriptorArchive() {}

    private static final class Archive {
        private static final Map<String, FileDescriptorProto> DEFINITIONS = readDefinitions();
        private static final Map<String, FileDescriptor> RESOLVED = new HashMap<>();
    }

    static FileDescriptor findFile(String name) {
        synchronized (Archive.RESOLVED) {
            try {
                return resolve(name, new HashSet<>());
            } catch (DescriptorValidationException exception) {
                throw new IllegalStateException("Invalid archived protocol " + name, exception);
            }
        }
    }

    private static FileDescriptor resolve(String name, Set<String> visiting)
            throws DescriptorValidationException {
        var cached = Archive.RESOLVED.get(name);
        if (cached != null) return cached;
        var definition = Archive.DEFINITIONS.get(name);
        if (definition == null) return null;
        if (!visiting.add(name)) {
            throw new IllegalStateException("Cyclic archived protocol import " + name);
        }
        try {
            var dependencies = new ArrayList<FileDescriptor>();
            for (var dependencyName : definition.getDependencyList()) {
                var dependency = resolve(dependencyName, visiting);
                if (dependency == null) {
                    throw new IllegalStateException("Missing archived protocol " + dependencyName);
                }
                dependencies.add(dependency);
            }
            var descriptor =
                    FileDescriptor.buildFrom(definition, dependencies.toArray(FileDescriptor[]::new));
            Archive.RESOLVED.put(name, descriptor);
            return descriptor;
        } finally {
            visiting.remove(name);
        }
    }

    private static Map<String, FileDescriptorProto> readDefinitions() {
        try (var input = ProtocolDescriptorArchive.class.getResourceAsStream(
                "/protocol/diagnostic-descriptors.pb")) {
            if (input == null) {
                throw new IllegalStateException("The protocol descriptor archive is missing.");
            }
            var definitions = new HashMap<String, FileDescriptorProto>();
            for (var file : FileDescriptorSet.parseFrom(input).getFileList()) {
                if (definitions.put(file.getName(), file) != null) {
                    throw new IllegalStateException("Duplicate archived protocol " + file.getName());
                }
            }
            return Map.copyOf(definitions);
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read the protocol descriptor archive.", exception);
        }
    }
}

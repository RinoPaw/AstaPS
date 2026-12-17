#!/usr/bin/env python3
"""Replay the AstaPS 7.3 NT import, or verify the checked-in sources against the archive.

Python 3.10+, protobuf and protoc are required. No network access or client binary is used.
Only names and server-local compatibility types come from the checkout. Numeric values,
field types, oneofs, and command IDs for imported messages always come from the input.
"""

import argparse
from collections import defaultdict, deque
import hashlib
import json
from pathlib import Path
import re
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile

from google.protobuf import descriptor_pb2 as pb

ROOT = Path(__file__).resolve().parents[3]
PROTOS = Path("src/main/proto")
OPCODES = Path("src/main/java/emu/grasscutter/net/packet/PacketOpcodes.java")
PROTOCOL_NAMES = Path(__file__).with_name("names-7.3.json")
RAW = re.compile(r"[A-P]{11}")
CMD = re.compile(r"// CmdId: (\d+)\s+message (\w+)")


def snake(name):
    first = re.sub(r"([a-z0-9])([A-Z])", r"\1_\2", name)
    return re.sub(r"([A-Z]+)([A-Z][a-z])", r"\1_\2", first).lower()


def compile_sources(protoc, folder, sources, scratch):
    listing = scratch / "inputs.txt"
    listing.write_text("".join(f"{s}\n" for s in sorted(sources)), encoding="utf-8")
    result = scratch / "wire.pb"
    subprocess.run(
        [protoc, "-I.", f"--descriptor_set_out={result}", f"@{listing}"],
        cwd=folder,
        check=True,
    )
    return pb.FileDescriptorSet.FromString(result.read_bytes())


def read_input(archive, names, protoc, scratch):
    with ZipFile(archive) as z:
        for filename, digest in names["sha256"].items():
            if z.getinfo(filename).file_size > 8 * 1024 * 1024:
                raise ValueError(f"Unexpected file size for {filename}")
            data = z.read(filename)
            if hashlib.sha256(data).hexdigest() != digest:
                raise ValueError(f"{filename} does not match the 7.3.0 import")
            (scratch / filename).write_bytes(data)
    translations = (scratch / "nameTranslation.txt").read_text(encoding="utf-8")
    nt = dict(line.strip().split(" - ", 1) for line in translations.splitlines() if " - " in line)
    raw = (scratch / "obfuscated.proto").read_text(encoding="utf-8")
    ids = {k: int(v) for v, k in CMD.findall(raw)}
    descriptor = compile_sources(protoc, scratch, ["obfuscated.proto"], scratch)
    return {m.name: m for m in descriptor.file[0].message_type}, nt, ids


def field_type(msg, field):
    """Resolve a map entry or an enum wrapper before computing dependencies."""
    target = field.type_name.split(".")[-1]
    if not target:
        target = pb.FieldDescriptorProto.Type.Name(field.type).removeprefix("TYPE_").lower()
    elif field.type_name.endswith(".Value"):
        target = field.type_name.split(".")[-2]
    if field.label != pb.FieldDescriptorProto.LABEL_REPEATED:
        return target
    for inner in msg.nested_type:
        if inner.name == target and inner.options.map_entry:
            key, value = inner.field
            return f"map<{field_type(msg, key)}, {field_type(msg, value)}>"
    return "repeated " + target


def closure(messages, nt, names):
    # Start from every translatable type, including supplemental names. Never select
    # an anonymous type just because it has a CmdId or appeared in a previous release.
    symbols = {}
    for raw in messages:
        name = names["types"].get(raw, nt.get(raw, raw))
        if name != raw:
            symbols[raw] = name
    named = len(symbols)
    pending = deque(symbols)
    types = {}
    while pending:
        raw = pending.popleft()
        msg = messages[raw]
        types[raw] = {f.name: field_type(msg, f) for f in msg.field}
        for value in types[raw].values():
            for ref in RAW.findall(value):
                if ref not in symbols:
                    symbols[ref] = ref
                    pending.append(ref)
    if len(set(symbols.values())) != len(symbols):
        raise ValueError("Duplicate full type name")
    print(f"{named} named types, {len(symbols) - named} required unnamed types")
    return symbols, types


def render_messages(messages, nt, ids, names, symbols, types):
    nested = defaultdict(list)
    edges = defaultdict(set)
    for raw, name in symbols.items():
        parent, _, child = name.rpartition(".")
        if parent:
            nested[parent].append((child, raw))
        top = name.partition(".")[0]
        for value in types[raw].values():
            for ref in RAW.findall(value):
                dep = symbols[ref].partition(".")[0]
                if dep != top:
                    edges[top].add(dep)

    def render(raw, indent=""):
        full = symbols[raw]
        name = full.split(".")[-1]
        msg = messages[raw]
        lines = []
        if raw in ids:
            lines.append(f"// CmdId: {ids[raw]}")
        if msg.enum_type:
            enum, = msg.enum_type
            lines.append(f"enum {name} {{")
            if len({v.number for v in enum.value}) != len(enum.value):
                lines.append("  option allow_alias = true;")
            for v in enum.value:
                default = name + "_" + snake(v.name).upper()
                label = names["enum_values"].get(raw, {}).get(v.name, default)
                lines.append(f"  {label} = {v.number};")
        else:
            lines.append(f"message {name} {{")
            for _, child in sorted(nested[full]):
                lines.extend(render(child, "  "))
            groups = defaultdict(list)
            for f in msg.field:
                wire = RAW.sub(lambda match: symbols[match[0]], types[raw][f.name])
                default = nt.get(f.name, f.name) if RAW.fullmatch(f.name) else snake(f.name)
                label = names["fields"].get(f.name, default)
                label = names["scoped"].get(raw, {}).get(f.name, label)
                line = f"  {wire} {label} = {f.number};"
                if f.HasField("oneof_index"):
                    groups[f.oneof_index].append("  " + line)
                else:
                    lines.append(line)
            defaults = ["detail"] if len(groups) == 1 else [f"detail_{i+1}" for i in range(len(groups))]
            for i, key in enumerate(names["oneofs"].get(raw, defaults)):
                lines.append(f"  oneof {key} {{")
                lines.extend(groups[i])
                lines.append("  }")
        lines.append("}")
        return [indent + line for line in lines]

    contents = {v: "\n".join(render(k)) for k, v in symbols.items() if "." not in v}
    return contents, edges


def components(contents, edges):
    """Only mutually recursive top-level types must share a file."""
    stack, active, index, low, groups = [], set(), {}, {}, []

    def visit(name):
        index[name] = low[name] = len(index)
        stack.append(name)
        active.add(name)
        for child in sorted(edges[name]):
            if child not in index:
                visit(child)
                low[name] = min(low[name], low[child])
            elif child in active:
                low[name] = min(low[name], index[child])
        if low[name] != index[name]:
            return
        group = []
        while True:
            node = stack.pop()
            active.remove(node)
            group.append(node)
            if node == name:
                break
        groups.append(sorted(group, key=lambda item: (bool(RAW.fullmatch(item)), item)))

    for name in sorted(contents):
        if name not in index:
            visit(name)
    return groups


def split_files(contents, edges, names):
    groups = components(contents, edges)
    owners = {name: group[0] for group in groups for name in group}
    files = {}
    for group in groups:
        owner = group[0]
        imports = {owners[v] for n in group for v in edges[n] if owners[v] != owner}
        header = ['syntax = "proto3";', "", 'option java_package = "emu.grasscutter.net.proto";']
        if "_" in owner[1:] or re.search(r"\d", owner) or owner in names["explicit_outer"]:
            header.append(f'option java_outer_classname = "{owner}OuterClass";')
        if imports:
            header.append("")
            header.extend(f'import "{dep}.proto";' for dep in sorted(imports))
        files[owner + ".proto"] = "\n".join(header) + "\n\n" + "\n\n".join(contents[k] for k in group) + "\n"
    for local in names["local_files"]:
        filename = local + ".proto"
        source = (ROOT / PROTOS / filename).read_text(encoding="utf-8")
        if filename in files or CMD.search(source) or RAW.fullmatch(local):
            raise ValueError(f"Invalid compatibility definition {filename}")
        files[filename] = source
    if len({p.casefold() for p in files}) != len(files):
        raise ValueError("Case-insensitive file name collision")
    return files


def packet_opcodes(ids, symbols, disabled):
    active = {
        name: ids[k] for k, name in symbols.items()
        if k in ids and not RAW.fullmatch(name)
    }
    if len(set(active.values())) != len(active) or any(not 0 < v <= 65535 for v in active.values()):
        raise ValueError("Invalid or ambiguous named CmdId")
    if active.keys() & disabled.keys() or any(v > 0 for v in disabled.values()):
        raise ValueError("Compatibility routes must be distinct and non-positive")

    def section(title, rows):
        order = sorted(rows, key=lambda n: (n.lower().replace("_", ""), n))
        return "    // " + title + "\n" + "".join(
            f"    public static final int {name} = {rows[name]};\n" for name in order
        ) + "\n"

    print(f"{len(active)} unique, positive packet IDs")
    return (
        """package emu.grasscutter.net.packet;

import java.util.HashSet;
import java.util.List;

/** Client 7.3.0. The CmdId comments in src/main/proto are the source of wire IDs. */
public final class PacketOpcodes {
    private PacketOpcodes() {}

"""
        + section("7.3.0 messages", active)
        + section("Unresolved or retired routes. Non-positive values never go on the wire.", disabled)
        + """    public static final HashSet<Integer> BANNED_PACKETS =
            new HashSet<>(
                    List.of(
                            WorldOwnerBlossomScheduleInfoNotify,
                            SceneEntityDrownReq,
                            SetEntityClientDataNotify));
}
"""
    )


def verify_reachability(actual):
    """Independently walk the output descriptors so an extra anonymous root cannot slip in."""
    unnamed = {name for name in actual if RAW.fullmatch(name.rsplit(".", 1)[-1])}
    pending = deque(actual.keys() - unnamed)
    unseen = unnamed.copy()
    while pending:
        message = actual[pending.popleft()]
        if isinstance(message, pb.EnumDescriptorProto):
            continue
        # A map's value is a field of its synthetic entry message. Synthetic entries
        # are not schema roots and are omitted from the index of exported types.
        fields = list(message.field)
        for nested in message.nested_type:
            if nested.options.map_entry:
                fields.extend(nested.field)
        for field in fields:
            target = field.type_name.removeprefix(".")
            if target in unseen:
                unseen.remove(target)
                pending.append(target)
    if unseen:
        raise ValueError(f"Unreferenced obfuscated types: {sorted(unseen)[:10]}")
    print(f"All {len(unnamed)} unnamed types reachable from named definitions")


def validate_descriptors(compiled, raw_messages, symbols, local):
    """Compare the wire layout independently of the text renderer, including map values."""
    actual = {}

    def index(owner, prefix=""):
        for enum in owner.enum_type:
            actual[prefix + enum.name] = enum
        children = owner.message_type if isinstance(owner, pb.FileDescriptorProto) else owner.nested_type
        for msg in children:
            if not msg.options.map_entry:
                name = prefix + msg.name
                actual[name] = msg
                index(msg, name + ".")

    for file in compiled.file:
        if file.name.removesuffix(".proto") not in local:
            index(file)
    if set(actual) != set(symbols.values()):
        raise ValueError("The compiled types differ from the dependency closure")
    verify_reachability(actual)

    def wire(owner, field, original):
        reference = field.type_name.lstrip(".")
        for entry in owner.nested_type:
            if entry.options.map_entry and reference.endswith("." + entry.name):
                return ("map", field.label, tuple(wire(entry, f, original) for f in entry.field))
        if reference and original:
            # The input wraps each enum in a message with a single nested enum called Value.
            raw = reference.removeprefix("recovered73_wire.").removesuffix(".Value")
            reference = symbols[raw]
        group = field.oneof_index if field.HasField("oneof_index") else None
        return field.type, field.label, reference, group, field.proto3_optional

    field_count = enum_count = 0
    for raw, name in symbols.items():
        source = raw_messages[raw]
        target = actual[name]
        if source.enum_type:
            before = [v.number for v in source.enum_type[0].value]
            if not isinstance(target, pb.EnumDescriptorProto) or before != [v.number for v in target.value]:
                raise ValueError(f"Changed enum values in {name}")
            enum_count += 1
            continue
        if not isinstance(target, pb.DescriptorProto):
            raise ValueError(f"Expected message {name}")
        before = {f.number: wire(source, f, True) for f in source.field}
        after = {f.number: wire(target, f, False) for f in target.field}
        if before != after or len(source.oneof_decl) != len(target.oneof_decl):
            raise ValueError(f"Changed protobuf layout in {name}")
        field_count += len(after)
    print(f"Validated wire layouts for {field_count} fields and {enum_count} enums")


def write_and_compile(path, files, opcodes, protoc, scratch):
    directory = path / PROTOS
    directory.mkdir(parents=True)
    for name, contents in files.items():
        (directory / name).write_text(contents, encoding="utf-8", newline="\n")
    target = path / OPCODES
    target.parent.mkdir(parents=True)
    target.write_text(opcodes, encoding="utf-8", newline="\n")
    result = compile_sources(protoc, directory, files, scratch)
    if len(result.file) != len(files):
        raise ValueError("Descriptor count does not match the number of exported files")
    print(f"{len(files)} split proto files compiled")
    return result


def verify(path, files):
    expected = {PROTOS / name for name in files} | {OPCODES}
    existing = {p.relative_to(ROOT) for p in (ROOT / PROTOS).rglob("*.proto")} | {OPCODES}
    differences = expected ^ existing
    for name in expected & existing:
        if (ROOT / name).read_text(encoding="utf-8") != (path / name).read_text(encoding="utf-8"):
            differences.add(name)
    if differences:
        files = "\n".join(str(p) for p in sorted(differences)[:20])
        raise SystemExit(f"{len(differences)} differences in the checkout\n{files}")
    print("The checked-in schemas and PacketOpcodes.java match the archive import.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path, help="0.zip with obfuscated.proto and nameTranslation.txt")
    parser.add_argument("--protoc", default="protoc", help="Absolute path to protoc, or a name on PATH")
    parser.add_argument("--out", type=Path, help="Export to a new directory instead of checking the repo")
    args = parser.parse_args()
    if args.out and args.out.exists():
        parser.error("--out must point to a new directory")
    names = json.loads(PROTOCOL_NAMES.read_text(encoding="utf-8"))
    with TemporaryDirectory() as temp:
        scratch = Path(temp)
        messages, nt, ids = read_input(args.archive, names, args.protoc, scratch)
        symbols, fields = closure(messages, nt, names)
        contents, edges = render_messages(messages, nt, ids, names, symbols, fields)
        files = split_files(contents, edges, names)
        opcodes = packet_opcodes(ids, symbols, names["disabled"])
        path = args.out or scratch / "out"
        compiled = write_and_compile(path, files, opcodes, args.protoc, scratch)
        validate_descriptors(compiled, messages, symbols, set(names["local_files"]))
        if not args.out:
            verify(path, files)


if __name__ == "__main__":
    main()

# AstaPS 7.3 protocol

The 7.3.0 wire schema is in `src/main/proto/`. The generated Java files are checked in under
`src/generated/java/emu/grasscutter/net/proto/`. The Gradle source set compiles them with
`-Xlint:all -Werror`. The server uses the command registry in
`src/main/java/emu/grasscutter/net/packet/PacketOpcodes.java`.

## Rebuild from the checkout

Use JDK 21 from the repository root. Gradle selects the protoc version from the protobuf-java dependency.

```sh
bash gradlew generateProtocolJava lintGeneratedProtocolJava test jar -PskipHandbook=1 -PexcludeTags=integration
git diff --exit-code -- src/generated/java
```

The jar is `grasscutter-7.3.0.jar`. Integration tests also need MongoDB and the external
[AstaPS resources](https://github.com/MeChen618/AstaPS-Resource/tree/228a5c3f22bf61702f419a5665508c7d24fae92d).
This snapshot includes the 7.3 runtime updates on the 7.2 baseline.

## Replay the name translation

Only the replay needs the original `0.zip`, Python 3.10+, the Python protobuf package and protoc on PATH.
The import was checked with protobuf 7.36.2 and protoc 36.2. The archive is kept out of Git.

```sh
python3 -m pip install protobuf==7.36.2
python3 tools/protocol/remap/import_73.py /path/to/0.zip
python3 tools/protocol/remap/import_73.py /path/to/0.zip --out /tmp/astaps-73-export
```

By default the script rebuilds the schemas in a temporary directory and compares every file and
`PacketOpcodes.java` with the checkout. The optional export directory must be new. Use
`--protoc /absolute/path/to/protoc` to select a particular executable. Java generation is a separate
Gradle task and needs no archive, Python, or client installation.

| Input | Header | SHA-256 |
| --- | --- | --- |
| `obfuscated.proto` | 7.3.0 | `31f652f1c80bd20816404b3c6783eff2db659cc9cfb63a50af0a32b0b8a40fd7` |
| `nameTranslation.txt` | 7.2.50 Windows x64 Beta, 汐月•DeepBule | `1e93041a740e999545e3fee851cbffebf32ace5b3542dbb32c9cae20e433644a` |

The NT file is byte-identical to the one in
[go_proto 7.2.50](https://github.com/MeChen618/go_proto/tree/3fa5cad0ee954f2810c6e36a329b711b1b4c6ea3/7.2.50).
Its 10,083 keys directly name 6,097 of the 10,238 input declarations, including 1,960 commands.
The corresponding scoped table helps distinguish fields with the same raw name in different messages.
The checked-in [name overrides](../tools/protocol/remap/names-7.3.json) also record names matched to
existing server types, nested types, enums, and Android command registrations across 7.2 and 7.3.
All imported field numbers, field types, enum numbers and command IDs come from the 7.3.0 input.

Nine additional commands and the ammunition entry type were identified using
`Deobfuscated_7.2.54_.proto`. The 7.2.54 command numbers and field layouts were matched to
the 7.2.50 reference, then the shared raw symbols and 7.3 registrations were checked against
the 7.3.0 input. The names are recorded in the overrides, so replay still needs only `0.zip`.
`WatcherChangeNotify` remains disabled because the two lists in the reference do not establish
which list, if any, represents removals.

A second pass matched 79 more command names between the 7.2.54 reference and
[go_proto 7.3.50](https://github.com/MeChen618/go_proto/tree/994e487bd4a23601a675347cb3af0453b26603ea/7.3.50).
The comparison ignored capitalization and underscores and checked field types, repetition,
maps and references against the 7.3.0 schema. It also identified 41 referenced types.
Registering these names does not implement the associated gameplay.

Five existing server packets now use IDs inferred from 7.3.0 client registrations.
The tests check the server's serialization and reply handling. The inferred meanings
still need verification with a live client.

| Packet | CmdId | Evidence for the mapping |
| --- | ---: | --- |
| `MarkNewNotify` | 1234 | The ID list shares its field symbol with the same four achievement commands across versions. |
| `GetPlayerBlacklistRsp` | 21305 | The friend list response appears between friend deletion and the PS4 block list update. |
| `SetChatEmojiCollectionRsp` | 26655 | A single return code follows the emoji collection query response in registration order. |
| `UnfreezeGroupLimitNotify` | 4561 | Only one client receiver has the scene and point ID pair. |
| `ShowClientGuideNotify` | 27585 | Of two single-string candidates with unique field symbols, the other belongs to the UGC dungeon group. |

## Selection and validation

1. Start with all 6,404 named types. Follow field references transitively through repeated fields,
   maps, oneofs and wrapped enums. This retains 828 otherwise unnamed dependencies. Keep unresolved
   fields of selected messages under their original names. Drop all 3,006 unreachable declarations.
2. Restore 503 nested types to their parents. Use one file per top-level type and group the six sets
   of mutually recursive types to avoid import cycles. Keep the 20 named server definitions listed in
   `local_files` for local use and compatibility, including `Retcode`. They have no active command IDs.
3. Compile the 6,733 split files. Compare both descriptor sets, including the numbers, types, labels,
   map entries and oneof membership of 24,726 fields and all numeric values of 439 enums.
4. Register 2,199 unique positive command IDs. The 16 above 32,767 require unsigned 16-bit decoding.
   The registry test compares every command with its schema and generated Java type, and checks
   handler registration for collisions. Non-positive markers are excluded from dispatch and sending.

## Compatibility notes

- The input does not specify the meaning of every field. Structural verification cannot establish
  the semantics of inferred names, especially single-field responses. Live client confirmation is
  still needed. The 7.2 gap list and bindings report describe the previous protocol.
- The Miliastra Wonderland lobby and Serenitea Pot remain outside this migration's feature checks.
  `BeyondLeaveHallRsp` and `GetPlayerHomeCompInfoReq` have no confirmed current IDs and remain disabled.
- Both battle pass tables use schedule `7300`. The resource dates are placeholders from 1998, so the
  displayed schedule uses six seven-day cycles anchored on Monday 2026-12-14 at 04:00 in Shanghai.
  Rolling the display window does not clear saved progress or grant rewards again.

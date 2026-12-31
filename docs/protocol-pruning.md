# Protocol source pruning

The executable compiles 2,432 schema files used by the server and its regression tests. This set includes transitive schema imports and four schemas used only by tests. The cleanup removed 4,301 other schema files and their generated Java files.

The full CmdId/name registry remains available. Protocol inspection and packet logging also support messages without generated classes through `src/main/resources/protocol/diagnostic-descriptors.pb`. This descriptor set contains all 6,733 files from the 7.3.0 schemas at commit `934782a3db7bf683892f8bf37bd78297a1304c78`. It was exported with protoc 4.36.2 using `--include_imports` and `--descriptor_set_out` before pruning.

Generated descriptors take precedence for retained messages. The archive provides structures for diagnostic queries and `DynamicMessage` parsing of other messages, and is loaded on demand. A future client-version update should export the archive from the complete schemas for that version.

The verification covers the current server sources, checked-in tests, schema imports, all archived descriptor dependency graphs, and dynamic diagnostic entry points. External plugins that directly link generated protocol classes require their own compatibility check.

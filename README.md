# AstaPS

English · [简体中文](README_zh-CN.md) · [繁體中文](README_zh-TW.md)

A private server for Genshin Impact **7.3.0**, built on Grasscutter.

> This is a research and preservation project. It is not affiliated with, endorsed by, or connected to HoYoverse / miHoYo in any way, and it is not for commercial use.

> [!WARNING]
> 7.3.0 support is currently in testing. See the [protocol import notes](docs/protocol-generation-7.3.md) for coverage, unverified mappings, and how to regenerate the Java sources.

## Requirements

| Component   | Details |
| ----------- | ------- |
| Java        | **JDK 21** to build and **Java 21** to run (uses Java 21 APIs such as virtual threads). |
| MongoDB     | Community Server, running before the server starts. |
| Game client | Genshin Impact **OS 7.3.0** (`GenshinImpact.exe`), with the bundled patch [patch/Astrolabe.dll](patch/Astrolabe.dll). |
| Resources   | Extract [AstaPS-Resource](https://github.com/MeChen618/AstaPS-Resource/tree/228a5c3f22bf61702f419a5665508c7d24fae92d) into `resources/` (7.3 runtime update on the 7.2 baseline). |

## Quick Start

### 1. Build

Make sure both `java -version` and `javac -version` point to **Java 21**, then run:

```sh
# Linux / macOS
./gradlew jar -PskipHandbook=1

# Windows (PowerShell / CMD)
.\gradlew.bat jar -PskipHandbook=1
```

This builds `grasscutter-7.3.0.jar` in the project root. Omit `-PskipHandbook=1` only if you want to build the in-game handbook (requires Node.js; currently broken and not required to run the server).

### 2. Run

1. Start MongoDB.
2. Extract the 7.3.0 resource pack into `resources/`.
3. Run `java -jar grasscutter-7.3.0.jar` once to generate `config.json` (it exits if anything essential is missing).
4. Start it again. By default, the dispatch server listens on `8088` and the game server listens on `22101`.

### 3. Install the Client Patch

The official client verifies the region signature, so a client patch is needed to connect to a local server:

1. Close the game client and open `GenshinImpact_Data/Plugins/`.
2. Back up and rename the original `Astrolabe.dll` to `Astrolabe_orig.dll` (keep the matching OS 7.3.0 `HYPass.dll` in the same folder).
3. Copy [patch/Astrolabe.dll](patch/Astrolabe.dll) into `GenshinImpact_Data/Plugins/Astrolabe.dll`.

By default, the patch connects to `http://127.0.0.1:8088` and keeps the native UID display. If your server uses a custom login RSA key, point `ASTAPS_PASSPORT_PUBLIC_KEY` to its XML public key file. Alternatively, you can route traffic with a proxy such as [GrasscutterTools](https://github.com/jie65535/GrasscutterCommandGenerator), Fiddler, or mitmproxy.

## Docker

Docker Compose bundles Java 21, Gradle, and MongoDB so you do not need to install them on the host:

```sh
cp .env.example .env
# On Linux, set ASTAPS_UID/ASTAPS_GID in .env to your user ID and create mount directories first:
mkdir -p docker_volumes/astaps-run docker_volumes/astaps-dev/gradle-cache docker_volumes/astaps-dev/handbook-node-modules

docker compose up --build
```

Use `docker compose up -d` to start in the background and `docker compose attach astaps-run` to open the server console. See the [Docker Guide](docs/docker.md) for port configuration (`docker-compose.yaml`), MongoDB access, the `astaps-dev` development shell, and container troubleshooting.

## Commands

In-game commands start with `/`; the server console omits it. Use `help` to list commands or `help <command> [subcommand...]` for syntax and aliases. The console supports Tab completion and prints matching syntax on invalid arguments.

Player selectors: `@UID`, `username@`, or `username@UID`. Account management is console-only.

```text
help teleport pos
give 202 --amount 3 @10001
```

See the [CLI migration guide](docs/cli-picocli-migration.md) for command details and the [command API v5 guide](docs/plugin-command-api-v5.md) for plugin development.

## Troubleshooting & Notes

<details>
<summary>Empty quest log on upgraded installations</summary>

Fresh configs enable quests by default. On an existing installation whose quest log is empty, verify that both `server.game.gameOptions.questing.enabled` and `server.game.enableScriptInBigWorld` are set to `true` in `config.json` (Docker: `docker_volumes/astaps-run/config.json`). Upgrades preserve settings that were explicitly disabled. Keep `questing.triggerAllOnLogin` at `false` unless you want bulk quest acceptance on login, then restart the server.

</details>

<details>
<summary>Build failures and Windows terminal encoding</summary>

- When reporting a build failure, include the console output starting from `FAILURE: Build failed with an exception` through the first `error:` / `Caused by:` line. `build/reports/problems/problems-report.html` may contain only deprecation warnings and is not enough on its own. Run `.\gradlew.bat jar -PskipHandbook=1 --stacktrace` to capture the full error.
- On Windows 10, use Windows Terminal with a font containing Chinese glyphs; in a legacy Command Prompt, run `chcp 65001` before launching Java. Log files are written as UTF-8.

</details>

## Contributing

Bug reports and pull requests are welcome. If you can fix a bug, please open a PR!

## Licence

Released under the **GNU General Public License v3.0**. See [`LICENSE`](LICENSE).

`LICENSE-ClassGraph.txt` is not this project's licence. ClassGraph is an MIT-licensed dependency whose compiled classes ship inside `grasscutter-7.3.0.jar`, and MIT asks only that its notice remain with the distribution.

## Credits

This server is based on **Grasscutter**. Reference projects: **LunaGC**, **HunkyMeow**.

The client patch bundled at [patch/Astrolabe.dll](patch/Astrolabe.dll) (GPL-3.0) is based on [hk4e-patch-universal](https://github.com/KitsukiDev/hk4e-patch-universal), the original hk4e-patch by [xeondev](https://git.xeondev.com/reversedrooms/hk4e-patch), and the original hk4e-patch-universal by [oureveryday](https://github.com/oureveryday/).

The import commit at the root of this repository credits by name the authors whose work it carries.

## Proto Sources

Protocol definitions sourced from **Shizuki♡**. NT is from **Shizuki♡**.

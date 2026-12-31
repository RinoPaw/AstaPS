# Contributing to AstaPS

Thanks for your interest in contributing to **AstaPS**! Bug reports, documentation improvements, and pull requests are all welcome.

> 欢迎提交 Issue、文档改进与 Pull Request！如果问题是关于一键启动器（自动下载、本地 MongoDB 启动或客户端补丁恢复），请前往 [AstaLauncher](https://github.com/MeChen618/AstaLauncher/issues) 仓库提交。

## Prerequisites / 环境要求

- **JDK 21** (`java -version` and `javac -version` must both report Java 21)
- **MongoDB 7.0.x (LTS)** for running the full server locally (unit tests without the `integration` tag run standalone without MongoDB or `resources/`)
- Optional: **Docker Compose** (see [`docs/docker.md`](docs/docker.md))

## Building & Testing / 构建与测试

`gradlew` is checked in without the executable bit on Linux/macOS; invoke it via `sh gradlew` (or run `chmod +x gradlew` locally):

```sh
# Build server JAR (Linux / macOS)
sh gradlew jar -PskipHandbook=1

# Build server JAR (Windows PowerShell / CMD)
.\gradlew.bat jar -PskipHandbook=1

# Run standalone unit tests (no MongoDB or resources/ required)
sh gradlew test -PexcludeTags=integration -PskipHandbook=1

# Run a single test class
sh gradlew test --tests "emu.grasscutter.game.quest.QuestTeamAndLevelTagTest" -PskipHandbook=1
```

Notes:
- Always pass `-PskipHandbook=1` unless you are specifically working on the handbook build.
- Do **not** run `./gradlew spotlessApply` globally on unrelated files — keep formatting changes scoped to the files you actually touch.

## Pull Request Guidelines / PR 规范

1. Branch from the latest `main` and keep each PR focused on a single issue or coherent feature.
2. Add or update JUnit 5 regression tests for bug fixes and behavioral changes whenever possible.
3. Verify your changes compile and pass relevant tests locally before opening a PR (`Build` CI runs `./gradlew jar -PskipHandbook=1`).
4. Never commit generated runtime files or local assets (`config.json`, `resources/`, `logs/`, `grasscutter-*.jar`).
5. Reference related issues in the PR description (e.g., `Fixes #123` or `Refs #123`).

## Reporting Bugs / 提交问题

- Use the [Issue Templates](https://github.com/MeChen618/AstaPS/issues/new/choose) and include your OS, Java version, MongoDB version, client version (`OS 7.3.0` / `CN 7.3.0`), and server commit/release.
- For **build failures**, paste the console output from `FAILURE: Build failed with an exception` through the first `error:` / `Caused by:` line (run `.\gradlew.bat jar -PskipHandbook=1 --stacktrace` if needed). `build/reports/problems/problems-report.html` alone is usually not sufficient.
- For **security vulnerabilities**, follow [`SECURITY.md`](SECURITY.md) instead of opening a public issue.

## Licensing / 许可协议

By contributing to AstaPS, you agree that your contributions will be licensed under the **GNU General Public License v3.0** ([`LICENSE`](LICENSE)).

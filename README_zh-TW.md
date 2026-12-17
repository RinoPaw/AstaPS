# AstaPS

[English](README.md) · [简体中文](README_zh-CN.md) · 繁體中文

一個基於 Grasscutter 的《原神》**7.3.0** 私人伺服器。

> 這是一個研究與保存性質的專案，與 HoYoverse / miHoYo 沒有任何從屬、背書或關聯，亦不作商業用途。

> [!WARNING]
> 7.3.0 適配仍在測試中。[協議更新說明](docs/protocol-generation-7.3.md)列出了涵蓋範圍、待確認的對應關係和重新產生 Java 原始碼的方法。

## 環境與前置準備

| 項目 | 說明 |
| --- | --- |
| Java | 編譯需要 **JDK 21**，執行需要 **Java 21**（使用了虛擬執行緒等 Java 21 API）。 |
| MongoDB | Community Server，啟動伺服器前必須先執行。 |
| 遊戲客戶端 | 原神 **OS 7.3.0**（`GenshinImpact.exe`），搭配本倉庫自帶補丁 [patch/Astrolabe.dll](patch/Astrolabe.dll)。 |
| 資源檔 | 將 [AstaPS-Resource](https://github.com/MeChen618/AstaPS-Resource/tree/228a5c3f22bf61702f419a5665508c7d24fae92d) 解壓縮至 `resources/` 目錄（在 7.2 基礎上更新了 7.3 執行時期資料）。 |

## 快速開始

### 1. 編譯伺服器

先確認 `java -version` 與 `javac -version` 都指向 **Java 21**，接著執行：

```sh
# Linux / macOS
./gradlew jar -PskipHandbook=1

# Windows (PowerShell / CMD)
.\gradlew.bat jar -PskipHandbook=1
```

編譯產物 `grasscutter-7.3.0.jar` 會產生於專案根目錄。僅在需要編譯遊戲內手冊時才拿掉 `-PskipHandbook=1`（需要 Node.js，目前建置已損壞，執行伺服器不依賴手冊）。

### 2. 啟動伺服器

1. 啟動 MongoDB。
2. 將 7.3.0 資源包解壓縮進 `resources/`。
3. 執行 `java -jar grasscutter-7.3.0.jar` 一次，自動產生 `config.json`（缺少必要內容時會先停止）。
4. 再次啟動。預設 dispatch 監聽 `8088`，遊戲伺服器監聽 `22101`。

### 3. 安裝客戶端補丁

官方客戶端會校驗 region 簽名，直連本機私服需要安裝客戶端補丁：

1. 關閉遊戲客戶端，開啟 `GenshinImpact_Data/Plugins/` 目錄。
2. 備份原版 `Astrolabe.dll` 並重新命名為 `Astrolabe_orig.dll`（同目錄需保留對應的 OS 7.3.0 原版 `HYPass.dll`）。
3. 將本倉庫的 [patch/Astrolabe.dll](patch/Astrolabe.dll) 複製到 `GenshinImpact_Data/Plugins/Astrolabe.dll`。

補丁預設連線至 `http://127.0.0.1:8088`，並保留客戶端原版 UID 顯示。若伺服器使用自訂登入 RSA 金鑰，可透過環境變數 `ASTAPS_PASSPORT_PUBLIC_KEY` 指定對應的 XML 公鑰檔案。也可改用 [GrasscutterTools](https://github.com/jie65535/GrasscutterCommandGenerator) 內建代理、Fiddler 或 mitmproxy 轉發流量。

## Docker 部署

Docker Compose 已內建 Java 21、Gradle 與 MongoDB，無需在主機手動安裝：

```sh
cp .env.example .env
# Linux 主機需先在 .env 中將 ASTAPS_UID/ASTAPS_GID 設為目前使用者 ID，並先建立掛載目錄：
mkdir -p docker_volumes/astaps-run docker_volumes/astaps-dev/gradle-cache docker_volumes/astaps-dev/handbook-node-modules

docker compose up --build
```

背景啟動可用 `docker compose up -d`，進入伺服器主控台可用 `docker compose attach astaps-run`。完整的連接埠設定（`docker-compose.yaml`）、MongoDB 存取、`astaps-dev` 開發容器與排錯細節請見 [Docker 指南](docs/docker.md)。

## 常用指令

遊戲內指令以 `/` 開頭，伺服器主控台不需要。輸入 `help` 查看指令列表，輸入 `help <指令> [子指令...]` 查看語法及別名。主控台支援 Tab 補齊，參數錯誤時會顯示對應語法。

玩家選擇器支援 `@UID`、`username@` 和 `username@UID`。帳號管理僅限伺服器主控台。

```text
help teleport pos
give 202 --amount 3 @10001
```

詳細說明請見 [CLI 遷移文件](docs/cli-picocli-migration.md)；外掛開發者請參閱 [指令 API v5 文件](docs/plugin-command-api-v5.md)。

## 常見問題與說明

<details>
<summary>舊安裝升級後任務清單為空</summary>

新產生的設定預設開啟任務。舊安裝若任務清單為空，請檢查 `config.json`（Docker 對應 `docker_volumes/astaps-run/config.json`）中的 `server.game.gameOptions.questing.enabled` 和 `server.game.enableScriptInBigWorld`，兩項都應為 `true`。升級會保留既有設定中明確關閉的選項。`questing.triggerAllOnLogin` 保持 `false` 即可（僅控制登入時的批次接取，並非任務總開關）。修改後請重新啟動伺服器。

</details>

<details>
<summary>編譯失敗回報方式與 Windows 終端編碼</summary>

- 回報編譯失敗時，請保留主控台從 `FAILURE: Build failed with an exception` 開始到第一行 `error:` / `Caused by:` 的輸出；`build/reports/problems/problems-report.html` 可能僅含棄用警告，不足以判斷錯誤原因。請執行 `.\gradlew.bat jar -PskipHandbook=1 --stacktrace` 以取得完整錯誤訊息。
- Windows 10 建議使用含中文字型的 Windows Terminal；在傳統命令提示字元中請先執行 `chcp 65001` 再啟動 Java。日誌檔一律以 UTF-8 寫入。

</details>

## 參與貢獻

歡迎提交 Issue 與 Pull Request，如果你可以修復錯誤，請幫助我們！

## 授權

本專案採用 **GNU General Public License v3.0**，見 [`LICENSE`](LICENSE)。

`LICENSE-ClassGraph.txt` 不是本專案的授權條款。ClassGraph 是一個 MIT 授權的相依套件，它的 class 會被打包進 `grasscutter-7.3.0.jar`，而 MIT 只要求該聲明隨之一起帶著。

## 致謝

本伺服器基於 **Grasscutter**。參考專案：**LunaGC**、**HunkyMeow**。

本倉庫附帶的客戶端補丁 [patch/Astrolabe.dll](patch/Astrolabe.dll)（GPL-3.0）基於 [hk4e-patch-universal](https://github.com/KitsukiDev/hk4e-patch-universal)、[xeondev](https://git.xeondev.com/reversedrooms/hk4e-patch) 的原始 hk4e-patch 與 [oureveryday](https://github.com/oureveryday/) 的原始 hk4e-patch-universal。

本倉庫根部的匯入提交中，以姓名列出了它所承載的各位作者。

## Proto 來源

協議定義來自 **Shizuki♡**。NT 來自 **Shizuki♡**。

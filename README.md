# CrestMahjong

CrestMahjong 是 [CrestBoardGames](https://github.com/joe1220555/CrestBoardGames) 的獨立台灣十六張麻將遊戲模組，目標是在 Minecraft 世界內使用實體牌桌、麻將牌與點擊互動完成整場牌局。

## 安裝架構

```text
plugins/
├─ CrestBoardGames.jar
└─ CrestBoardGames/
   └─ modules/
      ├─ CrestMahjong.jar
      └─ CrestMahjong/
         ├─ config.yml
         └─ data/
```

Purpur 只載入核心插件；核心會驗證並載入本專案產生的 `CrestMahjong.jar`。

## 已完成

- 144 張台灣麻將牌與唯一牌 ID
- 洗牌、牌牆、發牌與連續補花
- 五組面子加一對將的胡牌判定
- 吃、碰、槓、胡宣告優先權
- 摸牌、打牌、過、吃、碰、明槓、胡與自摸回合狀態機
- 違規回合、重複回應與錯誤選牌防護
- 純 Java 自動測試

## 建置

需求：JDK 25。

```bash
./gradlew clean build
```

產物：`build/libs/CrestMahjong.jar`

`api/boardgames-api.jar` 是從 CrestBoardGames `6a5bd23` 建置的 compile-only API；它不會被封裝進模組成品。等核心 API 建立正式 Maven 發布流程後，會改成版本化依賴。

## 授權

本專案目前尚未選定授權條款。公開可見不代表已授權複製、散布或商業使用。

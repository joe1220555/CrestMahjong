# CrestMahjong

CrestMahjong 是 [CrestBoardGames](https://github.com/joe1220555/CrestBoardGames) 的獨立台灣十六張麻將遊戲模組，使用世界內實體牌桌、Oraxen 麻將牌與點擊互動完成整場牌局。Oraxen 是必要依賴。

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

建置也會產生 `build/distributions/CrestMahjong-distribution.zip`，其目錄可直接合併到伺服器的 `plugins/`：

```text
CrestBoardGames/modules/CrestMahjong.jar
Oraxen/items/crestmahjong.yml
Oraxen/pack/textures/crestmahjong/tiles/*.png
```

牌面採用 [lietxia/mahjong_graphic](https://github.com/lietxia/mahjong_graphic) 的預設直牌風格，第三方圖片授權說明收錄於 `oraxen/THIRD_PARTY_NOTICES.md`。

安裝後重新啟動伺服器，讓 Oraxen 產生並發送新的資源包。

## 遊玩指令

```text
/bg create mahjong       在玩家面前建立實體麻將桌
/bg join [房號]          加入等待中的牌桌
/bg start                房主在四人到齊後開始
/bg leave                離開牌桌；房主離開會拆除牌桌
/bg rooms                查看等待中的房間
```

遊戲開始後直接點擊自己看到的 Oraxen 麻將牌打牌；可宣告時，桌面會顯示私人的「吃、碰、槓、胡、過」互動按鈕。

`api/boardgames-api.jar` 是從 CrestBoardGames `6a5bd23` 建置的 compile-only API；它不會被封裝進模組成品。等核心 API 建立正式 Maven 發布流程後，會改成版本化依賴。

## 授權

本專案目前尚未選定授權條款。公開可見不代表已授權複製、散布或商業使用。

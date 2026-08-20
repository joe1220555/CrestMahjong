# Oraxen 安裝

CrestMahjong 強制依賴 Oraxen。將本目錄內容合併到伺服器的 `plugins/Oraxen/`：

```text
plugins/Oraxen/
├─ items/crestmahjong.yml
└─ pack/textures/crestmahjong/tiles/*.png
```

合併後重新啟動伺服器，或依 Oraxen 文件重新載入並產生資源包。玩家必須接受 Oraxen 資源包才能看見麻將牌面。

設定檔與 42 張牌面材質由 `tools/GenerateTileTextures.java` 產生。重新產生方式：

```bash
javac tools/GenerateTileTextures.java
java -cp tools GenerateTileTextures
```

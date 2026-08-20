# Oraxen 安裝

CrestMahjong 強制依賴 Oraxen。將本目錄內容合併到伺服器的 `plugins/Oraxen/`：

```text
plugins/Oraxen/
├─ items/crestmahjong.yml
└─ pack/textures/crestmahjong/tiles/*.png
```

合併後重新啟動伺服器，或依 Oraxen 文件重新載入並產生資源包。玩家必須接受 Oraxen 資源包才能看見麻將牌面。

全部 42 張牌面採用 `lietxia/mahjong_graphic` 的「預設風格／直牌」PNG，包含萬、筒、條、風牌、三元牌與台灣十六張使用的八張花牌。圖片來源、固定版本與授權條款記錄在 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

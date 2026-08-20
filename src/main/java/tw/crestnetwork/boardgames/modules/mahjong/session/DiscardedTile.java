package tw.crestnetwork.boardgames.modules.mahjong.session;

import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongSeat;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongTile;

import java.util.Objects;

public record DiscardedTile(MahjongSeat seat, MahjongTile tile) {
    public DiscardedTile {
        Objects.requireNonNull(seat, "seat");
        Objects.requireNonNull(tile, "tile");
    }
}

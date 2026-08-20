package tw.crestnetwork.boardgames.modules.mahjong.session;

import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongSeat;
import tw.crestnetwork.boardgames.modules.mahjong.rules.MahjongClaimType;

import java.util.List;
import java.util.Objects;

public record MahjongClaimRequest(MahjongSeat seat, MahjongClaimType type, List<Integer> concealedTileIds) {
    public MahjongClaimRequest {
        Objects.requireNonNull(seat, "seat");
        Objects.requireNonNull(type, "type");
        concealedTileIds = List.copyOf(concealedTileIds);
    }

    public static MahjongClaimRequest win(MahjongSeat seat) {
        return new MahjongClaimRequest(seat, MahjongClaimType.WIN, List.of());
    }
}

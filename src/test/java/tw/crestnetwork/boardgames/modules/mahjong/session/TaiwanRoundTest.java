package tw.crestnetwork.boardgames.modules.mahjong.session;

import org.junit.jupiter.api.Test;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongHand;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongMeld;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongMeldType;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongSeat;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongTile;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongTileType;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongWall;
import tw.crestnetwork.boardgames.modules.mahjong.model.TileSuit;
import tw.crestnetwork.boardgames.modules.mahjong.rules.MahjongClaimType;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaiwanRoundTest {
    @Test
    void allPlayersPassingAdvancesTurnAndDraws() {
        TaiwanDeal deal = new TaiwanDealer().deal(new Random(1220), MahjongSeat.EAST);
        TaiwanRound round = new TaiwanRound(deal, false);
        int tileId = round.hand(MahjongSeat.EAST).concealedTiles().getFirst().id();

        round.discard(MahjongSeat.EAST, tileId);
        round.pass(MahjongSeat.SOUTH);
        round.pass(MahjongSeat.WEST);
        round.pass(MahjongSeat.NORTH);

        assertEquals(TaiwanRoundPhase.AWAITING_DISCARD, round.phase());
        assertEquals(MahjongSeat.SOUTH, round.currentSeat());
        assertEquals(17, round.hand(MahjongSeat.SOUTH).concealedCount());
        assertEquals(1, round.discards(MahjongSeat.EAST).size());
    }

    @Test
    void rejectsOutOfTurnDiscardAndDuplicateResponse() {
        TaiwanRound round = new TaiwanRound(
                new TaiwanDealer().deal(new Random(7), MahjongSeat.EAST), false);
        int southTile = round.hand(MahjongSeat.SOUTH).concealedTiles().getFirst().id();
        assertThrows(IllegalStateException.class, () -> round.discard(MahjongSeat.SOUTH, southTile));

        int eastTile = round.hand(MahjongSeat.EAST).concealedTiles().getFirst().id();
        round.discard(MahjongSeat.EAST, eastTile);
        round.pass(MahjongSeat.SOUTH);
        assertThrows(IllegalStateException.class, () -> round.pass(MahjongSeat.SOUTH));
        assertThrows(IllegalArgumentException.class, () -> round.pass(MahjongSeat.EAST));
    }

    @Test
    void pongClaimsDiscardAndTransfersTurn() {
        TaiwanRound round = roundWithSouthPong();
        MahjongTileType discarded = round.lastDiscard().orElseThrow().tile().type();
        List<Integer> ids = round.hand(MahjongSeat.SOUTH).concealedTiles().stream()
                .filter(tile -> tile.type() == discarded).limit(2).map(MahjongTile::id).toList();

        round.claim(new MahjongClaimRequest(MahjongSeat.SOUTH, MahjongClaimType.PONG, ids));
        round.pass(MahjongSeat.WEST);
        round.pass(MahjongSeat.NORTH);

        assertEquals(MahjongSeat.SOUTH, round.currentSeat());
        assertEquals(TaiwanRoundPhase.AWAITING_DISCARD, round.phase());
        assertEquals(1, round.hand(MahjongSeat.SOUTH).melds().size());
        assertEquals(14, round.hand(MahjongSeat.SOUTH).concealedCount());
        assertTrue(round.discards(MahjongSeat.EAST).isEmpty());
    }

    @Test
    void nextPlayerMayChowWithSelectedSequence() {
        TaiwanRound round = roundWithSouthClaim(MahjongClaimType.CHOW, 2);
        List<Integer> ids = chowIds(round.hand(MahjongSeat.SOUTH), round.lastDiscard().orElseThrow().tile());

        round.claim(new MahjongClaimRequest(MahjongSeat.SOUTH, MahjongClaimType.CHOW, ids));
        round.pass(MahjongSeat.WEST);
        round.pass(MahjongSeat.NORTH);

        assertEquals(MahjongMeldType.CHOW, round.hand(MahjongSeat.SOUTH).melds().getFirst().type());
        assertEquals(14, round.hand(MahjongSeat.SOUTH).concealedCount());
        assertEquals(MahjongSeat.SOUTH, round.currentSeat());
    }

    @Test
    void exposedKongDrawsReplacementBeforeDiscard() {
        TaiwanRound round = roundWithSouthClaim(MahjongClaimType.KONG, 3);
        MahjongTileType discarded = round.lastDiscard().orElseThrow().tile().type();
        List<Integer> ids = round.hand(MahjongSeat.SOUTH).concealedTiles().stream()
                .filter(tile -> tile.type() == discarded).limit(3).map(MahjongTile::id).toList();

        round.claim(new MahjongClaimRequest(MahjongSeat.SOUTH, MahjongClaimType.KONG, ids));
        round.pass(MahjongSeat.WEST);
        round.pass(MahjongSeat.NORTH);

        assertEquals(MahjongMeldType.KONG, round.hand(MahjongSeat.SOUTH).melds().getFirst().type());
        assertEquals(14, round.hand(MahjongSeat.SOUTH).concealedCount());
        assertEquals(TaiwanRoundPhase.AWAITING_DISCARD, round.phase());
    }

    @Test
    void discardWinBeatsAnotherPlayersPong() {
        AtomicInteger ids = new AtomicInteger();
        Map<MahjongSeat, MahjongHand> hands = new EnumMap<>(MahjongSeat.class);
        MahjongHand east = hand(ids, filler(16));
        MahjongTile winningDiscard = new MahjongTile(ids.getAndIncrement(), MahjongTileType.RED_DRAGON);
        east.add(winningDiscard);
        hands.put(MahjongSeat.EAST, east);
        hands.put(MahjongSeat.SOUTH, hand(ids, waitingHand()));
        MahjongHand west = hand(ids, filler(14));
        west.add(new MahjongTile(ids.getAndIncrement(), MahjongTileType.RED_DRAGON));
        west.add(new MahjongTile(ids.getAndIncrement(), MahjongTileType.RED_DRAGON));
        hands.put(MahjongSeat.WEST, west);
        hands.put(MahjongSeat.NORTH, hand(ids, filler(16)));

        TaiwanRound round = new TaiwanRound(new TaiwanDeal(MahjongSeat.EAST,
                MahjongWall.shuffled(new Random(1)), hands), false);
        round.discard(MahjongSeat.EAST, winningDiscard.id());
        round.claim(MahjongClaimRequest.win(MahjongSeat.SOUTH));
        List<Integer> pongIds = west.concealedTiles().stream()
                .filter(tile -> tile.type() == MahjongTileType.RED_DRAGON)
                .map(MahjongTile::id).toList();
        round.claim(new MahjongClaimRequest(MahjongSeat.WEST, MahjongClaimType.PONG, pongIds));
        round.pass(MahjongSeat.NORTH);

        assertEquals(TaiwanRoundPhase.FINISHED, round.phase());
        assertEquals(TaiwanRoundEnd.DISCARD_WIN, round.roundEnd());
        assertEquals(List.of(MahjongSeat.SOUTH), round.winners());
    }

    @Test
    void validDealerHandMayDeclareSelfDraw() {
        AtomicInteger ids = new AtomicInteger();
        Map<MahjongSeat, MahjongHand> hands = new EnumMap<>(MahjongSeat.class);
        hands.put(MahjongSeat.EAST, hand(ids, winningHand()));
        hands.put(MahjongSeat.SOUTH, hand(ids, filler(16)));
        hands.put(MahjongSeat.WEST, hand(ids, filler(16)));
        hands.put(MahjongSeat.NORTH, hand(ids, filler(16)));
        TaiwanRound round = new TaiwanRound(new TaiwanDeal(MahjongSeat.EAST,
                MahjongWall.shuffled(new Random(2)), hands), false);

        round.declareSelfDraw(MahjongSeat.EAST);

        assertEquals(TaiwanRoundPhase.FINISHED, round.phase());
        assertEquals(TaiwanRoundEnd.SELF_DRAW, round.roundEnd());
        assertEquals(List.of(MahjongSeat.EAST), round.winners());
    }

    private TaiwanRound roundWithSouthPong() {
        for (int seed = 0; seed < 10_000; seed++) {
            TaiwanDeal deal = new TaiwanDealer().deal(new Random(seed), MahjongSeat.EAST);
            for (MahjongTile tile : deal.hand(MahjongSeat.EAST).concealedTiles()) {
                if (deal.hand(MahjongSeat.SOUTH).count(tile.type()) >= 2) {
                    TaiwanRound round = new TaiwanRound(deal, false);
                    round.discard(MahjongSeat.EAST, tile.id());
                    return round;
                }
            }
        }
        throw new AssertionError("找不到可測試碰牌的洗牌種子");
    }

    private TaiwanRound roundWithSouthClaim(MahjongClaimType claimType, int matchingTiles) {
        for (int seed = 0; seed < 100_000; seed++) {
            TaiwanDeal deal = new TaiwanDealer().deal(new Random(seed), MahjongSeat.EAST);
            for (MahjongTile tile : deal.hand(MahjongSeat.EAST).concealedTiles()) {
                boolean candidate = claimType == MahjongClaimType.CHOW
                        ? canChow(deal.hand(MahjongSeat.SOUTH), tile)
                        : deal.hand(MahjongSeat.SOUTH).count(tile.type()) >= matchingTiles;
                if (!candidate) {
                    continue;
                }
                TaiwanRound round = new TaiwanRound(deal, false);
                round.discard(MahjongSeat.EAST, tile.id());
                assertTrue(round.availableClaims(MahjongSeat.SOUTH).contains(claimType));
                return round;
            }
        }
        throw new AssertionError("找不到可測試 " + claimType + " 的洗牌種子");
    }

    private List<Integer> chowIds(MahjongHand hand, MahjongTile discarded) {
        List<MahjongTile> tiles = hand.concealedTiles();
        for (int first = 0; first < tiles.size(); first++) {
            for (int second = first + 1; second < tiles.size(); second++) {
                try {
                    new MahjongMeld(MahjongMeldType.CHOW,
                            List.of(tiles.get(first), tiles.get(second), discarded), false);
                    return List.of(tiles.get(first).id(), tiles.get(second).id());
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        throw new AssertionError("找不到吃牌組合");
    }

    private boolean canChow(MahjongHand hand, MahjongTile discarded) {
        try {
            chowIds(hand, discarded);
            return true;
        } catch (AssertionError ignored) {
            return false;
        }
    }

    private MahjongHand hand(AtomicInteger ids, List<MahjongTileType> types) {
        MahjongHand hand = new MahjongHand();
        types.forEach(type -> hand.add(new MahjongTile(ids.getAndIncrement(), type)));
        return hand;
    }

    private List<MahjongTileType> winningHand() {
        return List.of(
                m(1), m(1), m(1), m(2), m(3), m(4),
                p(3), p(4), p(5), s(6), s(7), s(8),
                MahjongTileType.EAST, MahjongTileType.EAST, MahjongTileType.EAST,
                MahjongTileType.RED_DRAGON, MahjongTileType.RED_DRAGON);
    }

    private List<MahjongTileType> waitingHand() {
        List<MahjongTileType> tiles = new java.util.ArrayList<>(winningHand());
        tiles.removeLast();
        return tiles;
    }

    private List<MahjongTileType> filler(int size) {
        List<MahjongTileType> result = new java.util.ArrayList<>();
        MahjongTileType[] pattern = {m(1), m(2), m(3), p(1), p(2), p(3), s(1), s(2), s(3)};
        for (int index = 0; index < size; index++) {
            result.add(pattern[index % pattern.length]);
        }
        return result;
    }

    private MahjongTileType m(int rank) {
        return MahjongTileType.suited(TileSuit.CHARACTERS, rank);
    }

    private MahjongTileType p(int rank) {
        return MahjongTileType.suited(TileSuit.DOTS, rank);
    }

    private MahjongTileType s(int rank) {
        return MahjongTileType.suited(TileSuit.BAMBOOS, rank);
    }
}

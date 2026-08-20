package tw.crestnetwork.boardgames.modules.mahjong.session;

import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongHand;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongMeld;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongMeldType;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongSeat;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongTile;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongTileType;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongWall;
import tw.crestnetwork.boardgames.modules.mahjong.rules.ClaimResolver;
import tw.crestnetwork.boardgames.modules.mahjong.rules.MahjongClaim;
import tw.crestnetwork.boardgames.modules.mahjong.rules.MahjongClaimType;
import tw.crestnetwork.boardgames.modules.mahjong.rules.TaiwanWinValidator;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;

public final class TaiwanRound {
    private final MahjongWall wall;
    private final Map<MahjongSeat, MahjongHand> hands;
    private final Map<MahjongSeat, List<MahjongTile>> discards = new EnumMap<>(MahjongSeat.class);
    private final Map<MahjongSeat, Optional<MahjongClaimRequest>> responses = new EnumMap<>(MahjongSeat.class);
    private final TaiwanWinValidator winValidator = new TaiwanWinValidator();
    private final ClaimResolver claimResolver = new ClaimResolver();
    private final boolean allowMultipleWinners;

    private MahjongSeat currentSeat;
    private TaiwanRoundPhase phase = TaiwanRoundPhase.AWAITING_DISCARD;
    private TaiwanRoundEnd roundEnd = TaiwanRoundEnd.NONE;
    private DiscardedTile lastDiscard;
    private List<MahjongSeat> winners = List.of();

    public TaiwanRound(TaiwanDeal deal, boolean allowMultipleWinners) {
        this.wall = deal.wall();
        this.hands = new EnumMap<>(MahjongSeat.class);
        this.hands.putAll(deal.hands());
        this.allowMultipleWinners = allowMultipleWinners;
        this.currentSeat = deal.dealer();
        for (MahjongSeat seat : MahjongSeat.values()) {
            discards.put(seat, new ArrayList<>());
        }
        validateDiscardCount(currentSeat);
    }

    public DiscardedTile discard(MahjongSeat seat, int tileId) {
        requirePhase(TaiwanRoundPhase.AWAITING_DISCARD);
        requireTurn(seat);
        validateDiscardCount(seat);

        MahjongTile tile = hand(seat).removeConcealed(tileId);
        discards.get(seat).add(tile);
        lastDiscard = new DiscardedTile(seat, tile);
        responses.clear();
        phase = TaiwanRoundPhase.AWAITING_CLAIMS;
        return lastDiscard;
    }

    public Set<MahjongClaimType> availableClaims(MahjongSeat seat) {
        requirePhase(TaiwanRoundPhase.AWAITING_CLAIMS);
        if (seat == lastDiscard.seat()) {
            return Set.of();
        }
        MahjongHand hand = hand(seat);
        MahjongTileType discarded = lastDiscard.tile().type();
        EnumSet<MahjongClaimType> available = EnumSet.noneOf(MahjongClaimType.class);

        List<MahjongTileType> withDiscard = new ArrayList<>(hand.concealedTypes());
        withDiscard.add(discarded);
        if (winValidator.canWin(withDiscard, hand.melds())) {
            available.add(MahjongClaimType.WIN);
        }
        if (hand.count(discarded) >= 2) {
            available.add(MahjongClaimType.PONG);
        }
        if (hand.count(discarded) >= 3) {
            available.add(MahjongClaimType.KONG);
        }
        if (seat == lastDiscard.seat().next() && hasChow(hand, discarded)) {
            available.add(MahjongClaimType.CHOW);
        }
        return Set.copyOf(available);
    }

    public void claim(MahjongClaimRequest request) {
        requirePhase(TaiwanRoundPhase.AWAITING_CLAIMS);
        requireUnanswered(request.seat());
        if (!availableClaims(request.seat()).contains(request.type())) {
            throw new IllegalArgumentException("目前不能宣告 " + request.type());
        }
        validateSelectedTiles(request);
        responses.put(request.seat(), Optional.of(request));
        resolveWhenReady();
    }

    public void pass(MahjongSeat seat) {
        requirePhase(TaiwanRoundPhase.AWAITING_CLAIMS);
        requireUnanswered(seat);
        responses.put(seat, Optional.empty());
        resolveWhenReady();
    }

    public void declareSelfDraw(MahjongSeat seat) {
        requirePhase(TaiwanRoundPhase.AWAITING_DISCARD);
        requireTurn(seat);
        MahjongHand hand = hand(seat);
        if (!winValidator.canWin(hand.concealedTypes(), hand.melds())) {
            throw new IllegalArgumentException("目前手牌不能自摸");
        }
        winners = List.of(seat);
        roundEnd = TaiwanRoundEnd.SELF_DRAW;
        phase = TaiwanRoundPhase.FINISHED;
    }

    private void resolveWhenReady() {
        if (responses.size() < MahjongSeat.values().length - 1) {
            return;
        }

        List<MahjongClaim> claims = responses.values().stream()
                .flatMap(Optional::stream)
                .map(request -> new MahjongClaim(request.seat(), request.type()))
                .toList();
        List<MahjongClaim> resolved = claimResolver.resolve(lastDiscard.seat(), claims, allowMultipleWinners);
        if (resolved.isEmpty()) {
            advanceAndDraw();
            return;
        }
        if (resolved.getFirst().type() == MahjongClaimType.WIN) {
            winners = resolved.stream().map(MahjongClaim::seat).toList();
            roundEnd = TaiwanRoundEnd.DISCARD_WIN;
            phase = TaiwanRoundPhase.FINISHED;
            return;
        }

        MahjongClaim winner = resolved.getFirst();
        MahjongClaimRequest request = responses.get(winner.seat()).orElseThrow();
        applyMeld(request);
    }

    private void applyMeld(MahjongClaimRequest request) {
        MahjongHand hand = hand(request.seat());
        List<MahjongTile> meldTiles = new ArrayList<>(hand.removeConcealed(request.concealedTileIds()));
        meldTiles.add(lastDiscard.tile());
        MahjongMeldType meldType = switch (request.type()) {
            case CHOW -> MahjongMeldType.CHOW;
            case PONG -> MahjongMeldType.PONG;
            case KONG -> MahjongMeldType.KONG;
            case WIN -> throw new IllegalStateException("胡牌不能建立面子");
        };
        hand.addMeld(new MahjongMeld(meldType, meldTiles, false));
        removeClaimedDiscard();
        currentSeat = request.seat();
        if (request.type() == MahjongClaimType.KONG && !drawReplacement(hand)) {
            finishWallExhausted();
            return;
        }
        phase = TaiwanRoundPhase.AWAITING_DISCARD;
        responses.clear();
        validateDiscardCount(currentSeat);
    }

    private void advanceAndDraw() {
        currentSeat = lastDiscard.seat().next();
        responses.clear();
        if (!drawLive(hand(currentSeat))) {
            finishWallExhausted();
            return;
        }
        phase = TaiwanRoundPhase.AWAITING_DISCARD;
        validateDiscardCount(currentSeat);
    }

    private boolean drawLive(MahjongHand hand) {
        while (!wall.isEmpty()) {
            MahjongTile tile = wall.draw();
            hand.add(tile);
            if (!tile.type().isFlower()) {
                return true;
            }
            if (!drawReplacement(hand)) {
                return false;
            }
            return true;
        }
        return false;
    }

    private boolean drawReplacement(MahjongHand hand) {
        while (!wall.isEmpty()) {
            MahjongTile tile = wall.drawReplacement();
            hand.add(tile);
            if (!tile.type().isFlower()) {
                return true;
            }
        }
        return false;
    }

    private void validateSelectedTiles(MahjongClaimRequest request) {
        int required = switch (request.type()) {
            case CHOW, PONG -> 2;
            case KONG -> 3;
            case WIN -> 0;
        };
        if (request.concealedTileIds().size() != required
                || request.concealedTileIds().stream().distinct().count() != required) {
            throw new IllegalArgumentException("宣告選牌數量錯誤");
        }

        List<MahjongTile> selected = request.concealedTileIds().stream()
                .map(hand(request.seat())::concealedTile).toList();
        if (request.type() == MahjongClaimType.PONG || request.type() == MahjongClaimType.KONG) {
            if (selected.stream().anyMatch(tile -> tile.type() != lastDiscard.tile().type())) {
                throw new IllegalArgumentException("碰或槓選到了不同的牌");
            }
        } else if (request.type() == MahjongClaimType.CHOW) {
            List<MahjongTile> chow = new ArrayList<>(selected);
            chow.add(lastDiscard.tile());
            new MahjongMeld(MahjongMeldType.CHOW, chow, false);
        }
    }

    private boolean hasChow(MahjongHand hand, MahjongTileType discarded) {
        if (!discarded.isSuited()) {
            return false;
        }
        int rank = discarded.rank();
        for (int start = Math.max(1, rank - 2); start <= Math.min(7, rank); start++) {
            boolean possible = true;
            for (int value = start; value < start + 3; value++) {
                if (value != rank && hand.count(MahjongTileType.suited(discarded.suit(), value)) == 0) {
                    possible = false;
                }
            }
            if (possible) {
                return true;
            }
        }
        return false;
    }

    private void removeClaimedDiscard() {
        List<MahjongTile> pile = discards.get(lastDiscard.seat());
        if (pile.isEmpty() || pile.getLast().id() != lastDiscard.tile().id()) {
            throw new IllegalStateException("棄牌池狀態不一致");
        }
        pile.removeLast();
    }

    private void finishWallExhausted() {
        roundEnd = TaiwanRoundEnd.WALL_EXHAUSTED;
        phase = TaiwanRoundPhase.FINISHED;
    }

    private void validateDiscardCount(MahjongSeat seat) {
        MahjongHand hand = hand(seat);
        int expected = 17 - hand.melds().size() * 3;
        if (hand.concealedCount() != expected) {
            throw new IllegalStateException("輪到打牌時手牌數錯誤：預期 " + expected + "，實際 " + hand.concealedCount());
        }
    }

    private void requireUnanswered(MahjongSeat seat) {
        if (seat == lastDiscard.seat()) {
            throw new IllegalArgumentException("打牌者不能宣告自己的棄牌");
        }
        if (responses.containsKey(seat)) {
            throw new IllegalStateException("玩家已經回應過這張棄牌");
        }
    }

    private void requireTurn(MahjongSeat seat) {
        if (seat != currentSeat) {
            throw new IllegalStateException("現在不是 " + seat + " 的回合");
        }
    }

    private void requirePhase(TaiwanRoundPhase expected) {
        if (phase != expected) {
            throw new IllegalStateException("目前階段是 " + phase + "，不是 " + expected);
        }
    }

    public MahjongHand hand(MahjongSeat seat) {
        MahjongHand hand = hands.get(seat);
        if (hand == null) {
            throw new NoSuchElementException("沒有座位 " + seat);
        }
        return hand;
    }

    public MahjongSeat currentSeat() {
        return currentSeat;
    }

    public TaiwanRoundPhase phase() {
        return phase;
    }

    public TaiwanRoundEnd roundEnd() {
        return roundEnd;
    }

    public Optional<DiscardedTile> lastDiscard() {
        return Optional.ofNullable(lastDiscard);
    }

    public List<MahjongTile> discards(MahjongSeat seat) {
        return List.copyOf(discards.get(seat));
    }

    public Collection<MahjongSeat> pendingResponders() {
        if (phase != TaiwanRoundPhase.AWAITING_CLAIMS) {
            return List.of();
        }
        return java.util.Arrays.stream(MahjongSeat.values())
                .filter(seat -> seat != lastDiscard.seat() && !responses.containsKey(seat)).toList();
    }

    public List<MahjongSeat> winners() {
        return winners;
    }
}

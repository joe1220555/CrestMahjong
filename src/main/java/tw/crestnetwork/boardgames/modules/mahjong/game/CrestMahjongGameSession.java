package tw.crestnetwork.boardgames.modules.mahjong.game;

import tw.crestnetwork.boardgames.api.GameAction;
import tw.crestnetwork.boardgames.api.GameCreationContext;
import tw.crestnetwork.boardgames.api.GameSession;
import tw.crestnetwork.boardgames.api.GameSnapshot;
import tw.crestnetwork.boardgames.api.GameStatus;
import tw.crestnetwork.boardgames.api.PhysicalPiece;
import tw.crestnetwork.boardgames.api.PhysicalTable;
import tw.crestnetwork.boardgames.api.TablePosition;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongHand;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongMeld;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongMeldType;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongSeat;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongTile;
import tw.crestnetwork.boardgames.modules.mahjong.model.MahjongTileType;
import tw.crestnetwork.boardgames.modules.mahjong.rules.MahjongClaimType;
import tw.crestnetwork.boardgames.modules.mahjong.rules.TaiwanWinValidator;
import tw.crestnetwork.boardgames.modules.mahjong.session.MahjongClaimRequest;
import tw.crestnetwork.boardgames.modules.mahjong.session.TaiwanDeal;
import tw.crestnetwork.boardgames.modules.mahjong.session.TaiwanDealer;
import tw.crestnetwork.boardgames.modules.mahjong.session.TaiwanRound;
import tw.crestnetwork.boardgames.modules.mahjong.session.TaiwanRoundEnd;
import tw.crestnetwork.boardgames.modules.mahjong.session.TaiwanRoundPhase;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public final class CrestMahjongGameSession implements GameSession {
    private static final MahjongSeat[] SEATS = MahjongSeat.values();

    private final UUID roomId;
    private final PhysicalTable table;
    private final Map<UUID, MahjongSeat> playerSeats = new LinkedHashMap<>();
    private final Map<MahjongSeat, UUID> seatPlayers = new EnumMap<>(MahjongSeat.class);
    private final TaiwanWinValidator winValidator = new TaiwanWinValidator();
    private GameStatus status = GameStatus.WAITING;
    private TaiwanRound round;
    private long revision;

    public CrestMahjongGameSession(GameCreationContext context) {
        this.roomId = context.roomId();
        this.table = context.table();
        renderLobby();
    }

    @Override
    public UUID roomId() {
        return roomId;
    }

    @Override
    public GameStatus status() {
        return status;
    }

    @Override
    public void start() {
        if (status != GameStatus.WAITING) {
            throw new IllegalStateException("牌局已經開始");
        }
        if (playerSeats.size() != 4) {
            throw new IllegalStateException("台灣麻將需要四位玩家，目前只有 " + playerSeats.size() + " 位");
        }
        status = GameStatus.STARTING;
        TaiwanDeal deal = new TaiwanDealer().deal(new Random(), MahjongSeat.EAST);
        round = new TaiwanRound(deal, false);
        status = GameStatus.PLAYING;
        revision++;
        try {
            renderRound();
        } catch (RuntimeException exception) {
            status = GameStatus.CANCELLED;
            table.clear();
            throw new IllegalStateException("無法顯示 Oraxen 麻將牌，請確認已安裝 CrestMahjong Oraxen 資源", exception);
        }
    }

    @Override
    public void handleAction(UUID playerId, GameAction action) {
        switch (action.type()) {
            case "player-join" -> join(playerId);
            case "player-leave" -> leave(playerId);
            case "piece-click" -> click(playerId, String.valueOf(action.data().get("piece-id")));
            default -> throw new IllegalArgumentException("不支援的麻將動作：" + action.type());
        }
    }

    private void join(UUID playerId) {
        if (status != GameStatus.WAITING || playerSeats.containsKey(playerId)) {
            return;
        }
        MahjongSeat seat = java.util.Arrays.stream(SEATS).filter(value -> !seatPlayers.containsKey(value))
                .findFirst().orElseThrow(() -> new IllegalStateException("牌桌已滿"));
        playerSeats.put(playerId, seat);
        seatPlayers.put(seat, playerId);
        revision++;
        renderLobby();
    }

    private void leave(UUID playerId) {
        MahjongSeat seat = playerSeats.remove(playerId);
        if (seat == null) {
            return;
        }
        seatPlayers.remove(seat);
        if (status == GameStatus.PLAYING || status == GameStatus.STARTING) {
            status = GameStatus.CANCELLED;
            renderMessage("玩家離線，牌局已取消");
        } else {
            renderLobby();
        }
        revision++;
    }

    private void click(UUID playerId, String pieceId) {
        if (status != GameStatus.PLAYING) {
            return;
        }
        MahjongSeat seat = playerSeats.get(playerId);
        if (seat == null) {
            return;
        }
        try {
            if (pieceId.startsWith("hand:")) {
                String[] parts = pieceId.split(":");
                if (parts.length == 3 && MahjongSeat.valueOf(parts[1]) == seat) {
                    round.discard(seat, Integer.parseInt(parts[2]));
                }
            } else if (pieceId.startsWith("claim:")) {
                String[] parts = pieceId.split(":");
                MahjongClaimType type = MahjongClaimType.valueOf(parts[2]);
                round.claim(claimRequest(seat, type));
            } else if (pieceId.equals("pass:" + seat)) {
                round.pass(seat);
            } else if (pieceId.equals("selfdraw:" + seat)) {
                round.declareSelfDraw(seat);
            }
            revision++;
            updateFinishedStatus();
            renderRound();
        } catch (RuntimeException ignored) {
            // Invalid or stale display clicks are safely ignored; the next render removes them.
        }
    }

    private MahjongClaimRequest claimRequest(MahjongSeat seat, MahjongClaimType type) {
        if (type == MahjongClaimType.WIN) {
            return MahjongClaimRequest.win(seat);
        }
        MahjongHand hand = round.hand(seat);
        MahjongTile discarded = round.lastDiscard().orElseThrow().tile();
        int count = type == MahjongClaimType.KONG ? 3 : 2;
        List<Integer> selected;
        if (type == MahjongClaimType.CHOW) {
            selected = firstChow(hand, discarded);
        } else {
            selected = hand.concealedTiles().stream().filter(tile -> tile.type() == discarded.type())
                    .limit(count).map(MahjongTile::id).toList();
        }
        return new MahjongClaimRequest(seat, type, selected);
    }

    private List<Integer> firstChow(MahjongHand hand, MahjongTile discarded) {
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
        throw new NoSuchElementException("沒有可以吃的牌型");
    }

    private void updateFinishedStatus() {
        if (round.phase() == TaiwanRoundPhase.FINISHED) {
            status = GameStatus.FINISHED;
        }
    }

    private void renderLobby() {
        table.clear();
        put("title", "台灣十六張麻將\n等待玩家 " + playerSeats.size() + "/4", 0, 1.3, 0, null, false);
        for (MahjongSeat seat : SEATS) {
            UUID player = seatPlayers.get(seat);
            String text = seatName(seat) + "：" + (player == null ? "等待加入" : player.toString().substring(0, 8));
            Position position = seatLabelPosition(seat);
            put("seat:" + seat, text, position.x(), 0.65, position.z(), null, false);
        }
    }

    private void renderRound() {
        table.clear();
        if (round.phase() == TaiwanRoundPhase.FINISHED) {
            String result = switch (round.roundEnd()) {
                case SELF_DRAW -> "自摸：" + names(round.winners());
                case DISCARD_WIN -> "胡牌：" + names(round.winners());
                case WALL_EXHAUSTED -> "流局：牌牆已摸完";
                case NONE -> "牌局結束";
            };
            renderMessage(result);
            renderDiscards();
            return;
        }

        put("status", "目前：" + seatName(round.currentSeat()) + "\n"
                + (round.phase() == TaiwanRoundPhase.AWAITING_DISCARD ? "請打牌" : "等待吃碰槓胡"),
                0, 1.35, 0, null, false);
        for (MahjongSeat seat : SEATS) {
            renderHand(seat);
            renderMelds(seat);
        }
        renderDiscards();
        renderActions();
    }

    private void renderHand(MahjongSeat seat) {
        UUID owner = seatPlayers.get(seat);
        if (owner == null) {
            return;
        }
        List<MahjongTile> tiles = round.hand(seat).concealedTiles();
        for (int index = 0; index < tiles.size(); index++) {
            MahjongTile tile = tiles.get(index);
            Position position = handPosition(seat, index, tiles.size());
            putTile("hand:" + seat + ":" + tile.id(), tile, position.x(), 0.55,
                    position.z(), owner, true);
        }
        if (!round.hand(seat).flowers().isEmpty()) {
            String flowers = round.hand(seat).flowers().stream().map(tile -> tile.type().displayName())
                    .reduce((left, right) -> left + " " + right).orElse("");
            Position label = seatLabelPosition(seat);
            put("flowers:" + seat, "花：" + flowers, label.x(), 0.9, label.z(), owner, true);
        }
    }

    private void renderMelds(MahjongSeat seat) {
        List<MahjongMeld> melds = round.hand(seat).melds();
        if (melds.isEmpty()) {
            return;
        }
        String text = melds.stream().map(meld -> meld.tiles().stream().map(tile -> tile.type().displayName())
                        .reduce((left, right) -> left + right).orElse(""))
                .reduce((left, right) -> left + " | " + right).orElse("");
        Position position = meldPosition(seat);
        put("melds:" + seat, text, position.x(), 0.45, position.z(), null, false);
    }

    private void renderDiscards() {
        List<MahjongTile> all = new ArrayList<>();
        for (MahjongSeat seat : SEATS) {
            all.addAll(round.discards(seat));
        }
        for (int index = 0; index < all.size(); index++) {
            int row = index / 8;
            int column = index % 8;
            putTile("discard:" + all.get(index).id(), all.get(index),
                    -1.4 + column * 0.4, 0.35, -0.6 + row * 0.35, null, false);
        }
    }

    private void renderActions() {
        if (round.phase() == TaiwanRoundPhase.AWAITING_CLAIMS) {
            for (MahjongSeat seat : round.pendingResponders()) {
                UUID owner = seatPlayers.get(seat);
                if (owner == null) {
                    continue;
                }
                Set<MahjongClaimType> claims = round.availableClaims(seat);
                int index = 0;
                for (MahjongClaimType claim : claims) {
                    put("claim:" + seat + ":" + claim, claimText(claim), -0.9 + index++ * 0.55,
                            1.0, 0.8, owner, true);
                }
                put("pass:" + seat, "過", -0.9 + index * 0.55, 1.0, 0.8, owner, true);
            }
        } else if (round.phase() == TaiwanRoundPhase.AWAITING_DISCARD) {
            MahjongSeat seat = round.currentSeat();
            UUID owner = seatPlayers.get(seat);
            MahjongHand hand = round.hand(seat);
            if (owner != null && winValidator.canWin(hand.concealedTypes(), hand.melds())) {
                put("selfdraw:" + seat, "自摸", 0, 1.0, 0.8, owner, true);
            }
        }
    }

    private String claimText(MahjongClaimType type) {
        return switch (type) {
            case CHOW -> "吃";
            case PONG -> "碰";
            case KONG -> "槓";
            case WIN -> "胡";
        };
    }

    private String names(List<MahjongSeat> seats) {
        return seats.stream().map(this::seatName).reduce((left, right) -> left + "、" + right).orElse("無");
    }

    private String seatName(MahjongSeat seat) {
        return switch (seat) {
            case EAST -> "東家";
            case SOUTH -> "南家";
            case WEST -> "西家";
            case NORTH -> "北家";
        };
    }

    private void renderMessage(String text) {
        table.clear();
        put("result", text, 0, 1.3, 0, null, false);
    }

    private void put(String id, String text, double x, double y, double z, UUID owner, boolean privatePiece) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("text", text);
        state.put("width", 0.48);
        state.put("height", 0.38);
        state.put("private", privatePiece);
        if (owner != null) {
            state.put("owner", owner.toString());
        }
        table.putPiece(new PhysicalPiece(id, "minecraft:paper", TablePosition.at(x, y, z), state));
    }

    private void putTile(String id, MahjongTile tile, double x, double y, double z,
                         UUID owner, boolean privatePiece) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("item", true);
        state.put("width", 0.34);
        state.put("height", 0.48);
        state.put("private", privatePiece);
        if (owner != null) {
            state.put("owner", owner.toString());
        }
        String model = "crest_mahjong_" + tile.type().name().toLowerCase(Locale.ROOT);
        table.putPiece(new PhysicalPiece(id, model, new TablePosition(x, y, z, 0, 0, 0.32f), state));
    }

    private Position handPosition(MahjongSeat seat, int index, int size) {
        double offset = (index - (size - 1) / 2.0) * 0.24;
        return switch (seat) {
            case EAST -> new Position(offset, 1.75);
            case SOUTH -> new Position(-1.75, -offset);
            case WEST -> new Position(-offset, -1.75);
            case NORTH -> new Position(1.75, offset);
        };
    }

    private Position seatLabelPosition(MahjongSeat seat) {
        return switch (seat) {
            case EAST -> new Position(0, 2.25);
            case SOUTH -> new Position(-2.25, 0);
            case WEST -> new Position(0, -2.25);
            case NORTH -> new Position(2.25, 0);
        };
    }

    private Position meldPosition(MahjongSeat seat) {
        return switch (seat) {
            case EAST -> new Position(-1.35, 1.35);
            case SOUTH -> new Position(-1.35, -1.35);
            case WEST -> new Position(1.35, -1.35);
            case NORTH -> new Position(1.35, 1.35);
        };
    }

    @Override
    public GameSnapshot snapshot() {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("status", status.name());
        state.put("players", playerSeats.entrySet().stream().collect(java.util.stream.Collectors.toMap(
                entry -> entry.getKey().toString(), entry -> entry.getValue().name())));
        if (round != null) {
            state.put("phase", round.phase().name());
            state.put("current-seat", round.currentSeat().name());
            state.put("round-end", round.roundEnd().name());
        }
        return new GameSnapshot(revision, 1, state);
    }

    @Override
    public void shutdown() {
        if (status != GameStatus.FINISHED) {
            status = GameStatus.CANCELLED;
        }
        table.clear();
    }

    private record Position(double x, double z) {
    }
}

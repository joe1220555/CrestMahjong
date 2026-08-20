package tw.crestnetwork.boardgames.modules.mahjong.game;

import org.junit.jupiter.api.Test;
import tw.crestnetwork.boardgames.api.GameAction;
import tw.crestnetwork.boardgames.api.GameCreationContext;
import tw.crestnetwork.boardgames.api.GameStatus;
import tw.crestnetwork.boardgames.api.PhysicalPiece;
import tw.crestnetwork.boardgames.api.PhysicalTable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrestMahjongGameSessionTest {
    @Test
    void fourPlayersCanStartDiscardPassAndAdvanceTurn() {
        UUID roomId = UUID.randomUUID();
        FakeTable table = new FakeTable(roomId);
        CrestMahjongGameSession session = new CrestMahjongGameSession(
                new GameCreationContext(roomId, Map.of(), table));
        UUID east = UUID.randomUUID();
        UUID south = UUID.randomUUID();
        UUID west = UUID.randomUUID();
        UUID north = UUID.randomUUID();

        for (UUID player : new UUID[]{east, south, west, north}) {
            session.handleAction(player, new GameAction("player-join", Map.of()));
        }
        session.start();

        assertEquals(GameStatus.PLAYING, session.status());
        PhysicalPiece eastTile = table.pieces().stream()
                .filter(piece -> piece.id().startsWith("hand:EAST:"))
                .findFirst().orElseThrow();
        assertTrue(eastTile.modelKey().startsWith("crest_mahjong_"));
        assertEquals(east.toString(), eastTile.publicState().get("owner"));

        click(session, east, eastTile.id());
        assertEquals("AWAITING_CLAIMS", session.snapshot().state().get("phase"));
        click(session, south, "pass:SOUTH");
        click(session, west, "pass:WEST");
        click(session, north, "pass:NORTH");

        assertEquals("AWAITING_DISCARD", session.snapshot().state().get("phase"));
        assertEquals("SOUTH", session.snapshot().state().get("current-seat"));
    }

    private void click(CrestMahjongGameSession session, UUID player, String pieceId) {
        session.handleAction(player, new GameAction("piece-click", Map.of("piece-id", pieceId)));
    }

    private static final class FakeTable implements PhysicalTable {
        private final UUID roomId;
        private final Map<String, PhysicalPiece> pieces = new LinkedHashMap<>();

        private FakeTable(UUID roomId) {
            this.roomId = roomId;
        }

        @Override public UUID roomId() { return roomId; }
        @Override public String worldName() { return "test"; }
        @Override public void putPiece(PhysicalPiece piece) { pieces.put(piece.id(), piece); }
        @Override public void removePiece(String pieceId) { pieces.remove(pieceId); }
        @Override public Optional<PhysicalPiece> piece(String pieceId) { return Optional.ofNullable(pieces.get(pieceId)); }
        @Override public Collection<PhysicalPiece> pieces() { return java.util.List.copyOf(pieces.values()); }
        @Override public void highlight(String pieceId, boolean highlighted) { }
        @Override public void clear() { pieces.clear(); }
    }
}

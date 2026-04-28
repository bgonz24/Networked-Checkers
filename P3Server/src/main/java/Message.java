import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Message implements Serializable {
    static final long serialVersionUID = 43L;

    public enum Type {
        LOGIN_REQUEST,
        LOGIN_RESPONSE,
        CHAT,
        MOVE,
        JOIN_QUEUE,
        CHALLENGE_REQUEST,
        CHALLENGE_RESPONSE,
        MATCH_FOUND,
        GAME_STATE,
        REMATCH_REQUEST,
        REMATCH_DECLINE,
        REMATCH_RESPONSE,
        USER_LIST,
        SERVER_STATE,
        SYSTEM
    }

    public final Type type;
    public final String sender;
    public final String recipient;
    public final String text;
    public final boolean success;
    public final String matchId;
    public final String color;
    public final String turn;
    public final String winner;
    public final boolean gameOver;
    public final int fromRow;
    public final int fromCol;
    public final int toRow;
    public final int toCol;
    public final int[][] board;
    public final List<String> users;
    public final List<String> matches;
    public final List<String> records;
    public final int waitingCount;

    public Message(
        Type type,
        String sender,
        String recipient,
        String text,
        boolean success,
        String matchId,
        String color,
        String turn,
        String winner,
        boolean gameOver,
        int fromRow,
        int fromCol,
        int toRow,
        int toCol,
        int[][] board,
        List<String> users,
        List<String> matches,
        List<String> records,
        int waitingCount
    ) {
        this.type = type;
        this.sender = sender;
        this.recipient = recipient;
        this.text = text;
        this.success = success;
        this.matchId = matchId;
        this.color = color;
        this.turn = turn;
        this.winner = winner;
        this.gameOver = gameOver;
        this.fromRow = fromRow;
        this.fromCol = fromCol;
        this.toRow = toRow;
        this.toCol = toCol;
        this.board = copyBoard(board);
        this.users = users == null ? new ArrayList<>() : new ArrayList<>(users);
        this.matches = matches == null ? new ArrayList<>() : new ArrayList<>(matches);
        this.records = records == null ? new ArrayList<>() : new ArrayList<>(records);
        this.waitingCount = waitingCount;
    }

    private static int[][] copyBoard(int[][] source) {
        if (source == null) {
            return null;
        }

        int[][] newBoard = new int[source.length][];
        for (int i = 0; i < source.length; i++) {
            if (source[i] == null) {
                newBoard[i] = null;
            } else {
                newBoard[i] = source[i].clone();
            }
        }
        return newBoard;
    }

    public static Message loginRequest(String username) {
        return new Message(
            Type.LOGIN_REQUEST,
            username,
            "SERVER",
            "",
            false,
            "",
            "",
            "",
            "",
            false,
            -1,
            -1,
            -1,
            -1,
            null,
            null,
            null,
            null,
            0
        );
    }

    public static Message loginResponse(boolean success, String text, String assignedName) {
        return new Message(Type.LOGIN_RESPONSE, "SERVER", assignedName, text, success, "", "", "", "", false, -1, -1, -1, -1, null, null, null, null, 0);
    }

    public static Message move(String sender, String matchId, int fromRow, int fromCol, int toRow, int toCol) {
        return new Message(Type.MOVE, sender, "SERVER", "", true, matchId, "", "", "", false, fromRow, fromCol, toRow, toCol, null, null, null, null, 0);
    }

    public static Message joinQueue(String sender) {
        return new Message(Type.JOIN_QUEUE, sender, "SERVER", "", true, "", "", "", "", false, -1, -1, -1, -1, null, null, null, null, 0);
    }

    public static Message challengeRequest(String sender, String recipient) {
        return new Message(Type.CHALLENGE_REQUEST, sender, recipient, "", true, "", "", "", "", false, -1, -1, -1, -1, null, null, null, null, 0);
    }

    public static Message challengeInvite(String challenger, String recipient, String text) {
        return new Message(Type.CHALLENGE_REQUEST, challenger, recipient, text, true, "", "", "", "", false, -1, -1, -1, -1, null, null, null, null, 0);
    }

    public static Message challengeResponse(String sender, String recipient, boolean accepted, String text) {
        return new Message(Type.CHALLENGE_RESPONSE, sender, recipient, text, accepted, "", "", "", "", false, -1, -1, -1, -1, null, null, null, null, 0);
    }

    public static Message chat(String sender, String recipient, String matchId, String text) {
        return new Message(Type.CHAT, sender, recipient, text, true, matchId, "", "", "", false, -1, -1, -1, -1, null, null, null, null, 0);
    }

    public static Message matchFound(String matchId, String opponent, String color, int[][] board, String turn) {
        return new Message(Type.MATCH_FOUND, "SERVER", opponent, "Match found", true, matchId, color, turn, "", false, -1, -1, -1, -1, board, null, null, null, 0);
    }

    public static Message gameState(
        String matchId,
        int[][] board,
        String turn,
        boolean gameOver,
        String winner,
        String text
    ) {
        return new Message(Type.GAME_STATE, "SERVER", "ALL", text, true, matchId, "", turn, winner, gameOver, -1, -1, -1, -1, board, null, null, null, 0);
    }

    public static Message rematchRequest(String sender, String matchId) {
        return new Message(Type.REMATCH_REQUEST, sender, "SERVER", "", true, matchId, "", "", "", false, -1, -1, -1, -1, null, null, null, null, 0);
    }

    public static Message rematchDecline(String sender, String matchId) {
        return new Message(Type.REMATCH_DECLINE, sender, "SERVER", "", true, matchId, "", "", "", false, -1, -1, -1, -1, null, null, null, null, 0);
    }

    public static Message rematchResponse(String sender, String matchId, boolean accepted, String text) {
        return new Message(Type.REMATCH_RESPONSE, sender, "ALL", text, accepted, matchId, "", "", "", false, -1, -1, -1, -1, null, null, null, null, 0);
    }

    public static Message userList(List<String> users) {
        return new Message(Type.USER_LIST, "SERVER", "ALL", "", true, "", "", "", "", false, -1, -1, -1, -1, null, users, null, null, 0);
    }

    public static Message serverState(List<String> users, List<String> matches, List<String> records, int waitingCount) {
        List<String> userData = users == null ? Collections.emptyList() : users;
        List<String> matchData = matches == null ? Collections.emptyList() : matches;
        List<String> recordData = records == null ? Collections.emptyList() : records;

        return new Message(
            Type.SERVER_STATE,
            "SERVER",
            "ALL",
            "",
            true,
            "",
            "",
            "",
            "",
            false,
            -1,
            -1,
            -1,
            -1,
            null,
            userData,
            matchData,
            recordData,
            waitingCount
        );
    }

    public static Message system(String text) {
        return new Message(Type.SYSTEM, "SERVER", "ALL", text, true, "", "", "", "", false, -1, -1, -1, -1, null, null, null, null, 0);
    }
}

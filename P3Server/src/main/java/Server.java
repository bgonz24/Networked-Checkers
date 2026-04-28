import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class Server {

    private int count = 1;
    private int matchCounter = 1;

    private final List<ClientThread> clients = new ArrayList<ClientThread>();
    private final Map<String, ClientThread> usersByName = new HashMap<String, ClientThread>();
    private final ArrayDeque<ClientThread> waitingQueue = new ArrayDeque<ClientThread>();
    private final Map<String, Match> matchesById = new HashMap<String, Match>();
    private final Map<String, Map<String, HeadToHeadRecord>> recordsByUser = new HashMap<String, Map<String, HeadToHeadRecord>>();
    private final Map<String, String> pendingChallengeByTarget = new HashMap<String, String>();
    private final Map<String, String> pendingChallengeByChallenger = new HashMap<String, String>();

    private final TheServer server;
    private final Consumer<Serializable> callback;

    Server(Consumer<Serializable> call) {
        this.callback = call;
        this.server = new TheServer();
        server.start();
    }

    private boolean isValidUsername(String name) {
        if (name == null) {
            return false;
        }

        String trimmed = name.trim();
        boolean formatOk = trimmed.matches("[A-Za-z0-9_]{3,16}");
        if (!formatOk) {
            return false;
        }
        return true;
    }

    private void enqueueForMatch(ClientThread c) {
        if (c == null || c.username == null) {
            return;
        }

        synchronized (this) {
            if (c.matchId == null && !waitingQueue.contains(c)) {
                waitingQueue.addLast(c);
            }
        }

        callback.accept("Queued for matchmaking: " + c.username);
        updateUserListForEveryone();
        attemptMatchmaking();
    }

    private void attemptMatchmaking() {
        while (true) {
            ClientThread p1 = null;
            ClientThread p2 = null;

            synchronized (this) {
                while (!waitingQueue.isEmpty()) {
                    ClientThread next = waitingQueue.peekFirst();
                    if (next == null || next.username == null || next.matchId != null || !next.isAlive()) {
                        waitingQueue.pollFirst();
                    } else {
                        break;
                    }
                }

                if (waitingQueue.size() < 2) {
                    break;
                }

                p1 = waitingQueue.pollFirst();
                p2 = waitingQueue.pollFirst();
            }

            if (p1 == null || p2 == null) {
                break;
            }

            createMatch(p1, p2);
        }

        updateUserListForEveryone();
    }

    private void createMatch(ClientThread p1, ClientThread p2) {
        Match m;
        synchronized (this) {
            String matchId = "M" + matchCounter;
            matchCounter++;
            m = new Match(matchId, p1, p2);
            matchesById.put(matchId, m);
            p1.matchId = matchId;
            p2.matchId = matchId;
        }

        callback.accept("Match " + m.id + " created: " + m.red.username + " (RED) vs " + m.black.username + " (BLACK)");

        p1.sendMessage(Message.matchFound(m.id, p2.username, m.getColorForPlayer(p1.username), m.copyBoard(), m.turnColor));
        p2.sendMessage(Message.matchFound(m.id, p1.username, m.getColorForPlayer(p2.username), m.copyBoard(), m.turnColor));
        sendGameState(m, "Match started. RED moves first.");
        pushServerState();
    }

    private Match getMatchForClient(ClientThread client) {
        synchronized (this) {
            if (client == null || client.matchId == null) {
                return null;
            }
            return matchesById.get(client.matchId);
        }
    }

    private void sendGameState(Match match, String text) {
        recordFinishedMatchIfNeeded(match);
        Message message = Message.gameState(match.id, match.copyBoard(), match.turnColor, match.gameOver, match.winner, text);
        match.red.sendMessage(message);
        match.black.sendMessage(message);
        callback.accept("[" + match.id + "] " + text);
        pushServerState();
    }

    private void updateUserListForEveryone() {
        Message update = Message.userList(getConnectedUsersWithStatus());
        List<ClientThread> snapshot;
        synchronized (this) {
            snapshot = new ArrayList<ClientThread>(clients);
        }

        for (ClientThread client : snapshot) {
            client.sendMessage(update);
        }

        callback.accept(update);
        pushServerState();
    }

    private void pushServerState() {
        Message snapshot = Message.serverState(getConnectedUsersWithStatus(), getMatchSummaries(), getRecordSummaries(), getWaitingCount());

        List<ClientThread> clientsSnapshot;
        synchronized (this) {
            clientsSnapshot = new ArrayList<ClientThread>(clients);
        }

        for (ClientThread oneClient : clientsSnapshot) {
            oneClient.sendMessage(snapshot);
        }

        callback.accept(snapshot);
    }

    private void ensureRecordBucket(String username) {
        if (username == null || username.isEmpty()) {
            return;
        }

        synchronized (this) {
            if (!recordsByUser.containsKey(username)) {
                recordsByUser.put(username, new HashMap<String, HeadToHeadRecord>());
            }
        }
    }

    private void recordFinishedMatchIfNeeded(Match match) {
        if (match == null || !match.gameOver || match.statsRecorded) {
            return;
        }

        match.statsRecorded = true;

        if (match.winner == null || match.winner.isEmpty() || "DRAW".equals(match.winner)) {
            return;
        }

        String loser = match.getOpponent(match.winner);
        if (loser == null || loser.isEmpty()) {
            return;
        }

        synchronized (this) {
            if (!recordsByUser.containsKey(match.winner)) {
                recordsByUser.put(match.winner, new HashMap<String, HeadToHeadRecord>());
            }
            if (!recordsByUser.containsKey(loser)) {
                recordsByUser.put(loser, new HashMap<String, HeadToHeadRecord>());
            }

            Map<String, HeadToHeadRecord> winnerMap = recordsByUser.get(match.winner);
            Map<String, HeadToHeadRecord> loserMap = recordsByUser.get(loser);

            HeadToHeadRecord winnerRecord = winnerMap.get(loser);
            if (winnerRecord == null) {
                winnerRecord = new HeadToHeadRecord();
                winnerMap.put(loser, winnerRecord);
            }

            HeadToHeadRecord loserRecord = loserMap.get(match.winner);
            if (loserRecord == null) {
                loserRecord = new HeadToHeadRecord();
                loserMap.put(match.winner, loserRecord);
            }

            winnerRecord.recordWin();
            loserRecord.recordLoss();
        }
    }

    private int getWaitingCount() {
        synchronized (this) {
            return waitingQueue.size();
        }
    }

    private List<String> getConnectedUsersWithStatus() {
        List<String> names = new ArrayList<String>();
        synchronized (this) {
            for (Map.Entry<String, ClientThread> pair : usersByName.entrySet()) {
                ClientThread oneClient = pair.getValue();
                String status = "Idle";
                if (oneClient.matchId != null) {
                    status = "In Match";
                } else if (pendingChallengeByTarget.containsKey(pair.getKey())) {
                    status = "Challenge Incoming";
                } else if (pendingChallengeByChallenger.containsKey(pair.getKey())) {
                    status = "Challenge Outgoing";
                } else if (waitingQueue.contains(oneClient)) {
                    status = "Waiting";
                }
                names.add(pair.getKey() + " (" + status + ")");
            }
        }

        Collections.sort(names);
        return names;
    }

    private List<String> getMatchSummaries() {
        List<String> summaries = new ArrayList<String>();
        synchronized (this) {
            for (Match oneMatch : matchesById.values()) {
                String state = "Turn: " + oneMatch.turnColor;
                if (oneMatch.gameOver) {
                    state = "Finished";
                }
                summaries.add(oneMatch.id + " | " + oneMatch.red.username + " vs " + oneMatch.black.username + " | " + state);
            }
        }

        Collections.sort(summaries);
        return summaries;
    }

    private List<String> getRecordSummaries() {
        List<String> summaries = new ArrayList<String>();
        synchronized (this) {
            for (Map.Entry<String, Map<String, HeadToHeadRecord>> oneUser : recordsByUser.entrySet()) {
                String username = oneUser.getKey();
                for (Map.Entry<String, HeadToHeadRecord> oneOpponent : oneUser.getValue().entrySet()) {
                    HeadToHeadRecord record = oneOpponent.getValue();
                    summaries.add(
                        username
                            + " -> "
                            + oneOpponent.getKey()
                            + " | W-L: "
                            + record.wins
                            + "-"
                            + record.losses
                            + " | Streak: "
                            + record.getStreakLabel()
                    );
                }
            }
        }

        Collections.sort(summaries);
        return summaries;
    }

    private void completeMatchBecauseDisconnect(Match match, String disconnectedUsername) {
        if (match == null || match.gameOver) {
            return;
        }

        match.gameOver = true;
        String winnerName = match.red.username.equals(disconnectedUsername) ? match.black.username : match.red.username;
        match.winner = winnerName;

        sendGameState(match, disconnectedUsername + " disconnected. " + winnerName + " wins by forfeit.");
    }

    private void dissolveFinishedMatch(Match match, String text) {
        if (match == null) {
            return;
        }

        synchronized (this) {
            if (!matchesById.containsKey(match.id)) {
                return;
            }

            matchesById.remove(match.id);
            if (match.red != null) {
                match.red.matchId = null;
            }
            if (match.black != null) {
                match.black.matchId = null;
            }
        }

        if (text != null && !text.isEmpty()) {
            if (match.red != null) {
                match.red.sendMessage(Message.system(text));
            }
            if (match.black != null) {
                match.black.sendMessage(Message.system(text));
            }
            callback.accept("[" + match.id + "] " + text);
        }

        updateUserListForEveryone();
    }

    private void removeClient(ClientThread client) {
        if (client == null) {
            return;
        }

        Match activeMatch;
        synchronized (this) {
            clients.remove(client);
            waitingQueue.remove(client);

            if (client.username != null && !client.username.isEmpty()) {
                clearPendingChallengesFor(client.username, "Challenge cancelled because a player disconnected.");
                usersByName.remove(client.username);
            }

            activeMatch = client.matchId == null ? null : matchesById.get(client.matchId);
        }

        if (activeMatch != null) {
            completeMatchBecauseDisconnect(activeMatch, client.username);
        }

        if (client.username != null && !client.username.isEmpty()) {
            callback.accept("User disconnected: " + client.username);
        }

        updateUserListForEveryone();
        attemptMatchmaking();
    }

    private void cleanupFinishedMatchIfBothGone(Match match) {
        if (match == null) {
            return;
        }

        synchronized (this) {
            boolean redPresent = usersByName.containsKey(match.red.username);
            boolean blackPresent = usersByName.containsKey(match.black.username);
            if (!redPresent && !blackPresent) {
                matchesById.remove(match.id);
            }
        }
    }

    private void clearPendingChallengesFor(String username, String reason) {
        if (username == null || username.isEmpty()) {
            return;
        }

        String target = pendingChallengeByChallenger.remove(username);
        if (target != null) {
            pendingChallengeByTarget.remove(target);

            ClientThread targetClient = usersByName.get(target);
            if (targetClient != null) {
                targetClient.sendMessage(Message.challengeResponse(username, target, false, reason));
            }

            ClientThread challengerClient = usersByName.get(username);
            if (challengerClient != null) {
                challengerClient.sendMessage(Message.challengeResponse(target, username, false, reason));
            }
        }

        String challenger = pendingChallengeByTarget.remove(username);
        if (challenger != null) {
            pendingChallengeByChallenger.remove(challenger);

            ClientThread challengerClient = usersByName.get(challenger);
            if (challengerClient != null) {
                challengerClient.sendMessage(Message.challengeResponse(username, challenger, false, reason));
            }

            ClientThread targetClient = usersByName.get(username);
            if (targetClient != null) {
                targetClient.sendMessage(Message.challengeResponse(challenger, username, false, reason));
            }
        }
    }

    private boolean playerHasAnyCapture(int[][] board, String color) {
        int sign = "RED".equals(color) ? 1 : -1;
        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                int piece = board[row][col];
                if (piece == 0 || Integer.signum(piece) != sign) {
                    continue;
                }
                if (pieceCanCapture(board, row, col)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean pieceCanCapture(int[][] board, int row, int col) {
        int piece = board[row][col];
        if (piece == 0) {
            return false;
        }

        int[][] deltas = { { -2, -2 }, { -2, 2 }, { 2, -2 }, { 2, 2 } };
        for (int[] delta : deltas) {
            int toRow = row + delta[0];
            int toCol = col + delta[1];
            if (!isInside(toRow, toCol) || board[toRow][toCol] != 0) {
                continue;
            }

            if (!canPieceMoveDirection(piece, delta[0])) {
                continue;
            }

            int midRow = row + delta[0] / 2;
            int midCol = col + delta[1] / 2;
            int middle = board[midRow][midCol];
            if (middle != 0 && Integer.signum(middle) != Integer.signum(piece)) {
                return true;
            }
        }
        return false;
    }

    private boolean playerHasAnyMove(int[][] board, String color) {
        int sign = "RED".equals(color) ? 1 : -1;
        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                int piece = board[row][col];
                if (piece == 0 || Integer.signum(piece) != sign) {
                    continue;
                }

                if (pieceCanCapture(board, row, col)) {
                    return true;
                }

                int[][] simple = { { -1, -1 }, { -1, 1 }, { 1, -1 }, { 1, 1 } };
                for (int[] move : simple) {
                    int toRow = row + move[0];
                    int toCol = col + move[1];
                    if (!isInside(toRow, toCol) || board[toRow][toCol] != 0) {
                        continue;
                    }
                    if (canPieceMoveDirection(piece, move[0])) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private int countPiecesForColor(int[][] board, String color) {
        int sign = "RED".equals(color) ? 1 : -1;
        int countPieces = 0;
        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                if (board[row][col] != 0 && Integer.signum(board[row][col]) == sign) {
                    countPieces++;
                }
            }
        }
        return countPieces;
    }

    private boolean isInside(int row, int col) {
        return row >= 0 && row < 8 && col >= 0 && col < 8;
    }

    private boolean canPieceMoveDirection(int piece, int rowDelta) {
        if (Math.abs(piece) == 2) {
            return true;
        }
        if (piece > 0) {
            return rowDelta < 0;
        }
        return rowDelta > 0;
    }

    private String applyMove(Match match, String username, int fromRow, int fromCol, int toRow, int toCol) {
        if (!isInside(fromRow, fromCol) || !isInside(toRow, toCol)) {
            return "Move is outside the board.";
        }

        int piece = match.board[fromRow][fromCol];
        if (piece == 0) {
            return "No piece at the selected source square.";
        }

        String color = match.getColorForPlayer(username);
        if (color == null) {
            return "Player is not part of this match.";
        }

        if (!color.equals(match.turnColor)) {
            return "It is not your turn.";
        }

        if ((piece > 0 && !"RED".equals(color)) || (piece < 0 && !"BLACK".equals(color))) {
            return "You can only move your own pieces.";
        }

        if ((toRow + toCol) % 2 == 0) {
            return "You can only move to dark squares.";
        }

        if (match.board[toRow][toCol] != 0) {
            return "Destination square is occupied.";
        }

        if (match.forcedRow >= 0 && (fromRow != match.forcedRow || fromCol != match.forcedCol)) {
            return "You must continue the multi-capture sequence with the same piece.";
        }

        int dr = toRow - fromRow;
        int dc = toCol - fromCol;
        if (Math.abs(dc) != Math.abs(dr)) {
            return "Checkers pieces move diagonally.";
        }

        boolean isJump = Math.abs(dr) == 2;
        boolean isSimple = Math.abs(dr) == 1;

        if (!isJump && !isSimple) {
            return "Move distance is not valid for checkers.";
        }

        if (!canPieceMoveDirection(piece, dr)) {
            return "This piece cannot move in that direction.";
        }

        boolean playerHasCapture = playerHasAnyCapture(match.board, color);
        if (isSimple && (playerHasCapture || match.forcedRow >= 0)) {
            return "A capture is available and must be taken.";
        }

        if (isJump) {
            int middleRow = fromRow + dr / 2;
            int middleCol = fromCol + dc / 2;
            int middle = match.board[middleRow][middleCol];
            if (middle == 0 || Integer.signum(middle) == Integer.signum(piece)) {
                return "Capture move must jump an opponent piece.";
            }
            match.board[middleRow][middleCol] = 0;
            match.nonCapturePly = 0;
        } else {
            match.nonCapturePly++;
        }

        match.board[toRow][toCol] = piece;
        match.board[fromRow][fromCol] = 0;

        if (piece == 1 && toRow == 0) {
            match.board[toRow][toCol] = 2;
        } else if (piece == -1 && toRow == 7) {
            match.board[toRow][toCol] = -2;
        }

        int movedPiece = match.board[toRow][toCol];

        if (isJump && pieceCanCapture(match.board, toRow, toCol)) {
            match.forcedRow = toRow;
            match.forcedCol = toCol;
            return "Capture recorded. Continue jumping with the same piece.";
        }

        match.forcedRow = -1;
        match.forcedCol = -1;

        match.turnColor = "RED".equals(match.turnColor) ? "BLACK" : "RED";

        if (countPiecesForColor(match.board, "RED") == 0) {
            match.gameOver = true;
            match.winner = match.black.username;
            return "Game over: " + match.winner + " wins.";
        }
        if (countPiecesForColor(match.board, "BLACK") == 0) {
            match.gameOver = true;
            match.winner = match.red.username;
            return "Game over: " + match.winner + " wins.";
        }

        if (!playerHasAnyMove(match.board, match.turnColor)) {
            match.gameOver = true;
            match.winner = "RED".equals(match.turnColor) ? match.black.username : match.red.username;
            return "Game over: " + match.winner + " wins. Opponent has no legal moves.";
        }

        if (match.nonCapturePly >= 80) {
            match.gameOver = true;
            match.winner = "DRAW";
            return "Game over: draw by 40-move rule.";
        }

        String actor = "BLACK";
        if (movedPiece > 0) {
            actor = "RED";
        }
        return actor + " moved. " + match.turnColor + " to play.";
    }

    public class TheServer extends Thread {

        @Override
        public void run() {
            try (ServerSocket mysocket = new ServerSocket(5555)) {
                callback.accept("Server started on port 5555.");

                while (true) {
                    Socket socket = mysocket.accept();
                    ClientThread c = new ClientThread(socket, count);
                    callback.accept("Incoming connection: client #" + count);

                    synchronized (Server.this) {
                        clients.add(c);
                    }

                    c.start();
                    count++;
                }
            } catch (Exception e) {
                callback.accept("Server socket did not launch");
            }
        }
    }

    class ClientThread extends Thread {

        private final Socket connection;
        private final int count;
        private ObjectInputStream in;
        private ObjectOutputStream out;
        private String username;
        private String matchId;

        ClientThread(Socket s, int count) {
            this.connection = s;
            this.count = count;
        }

        public synchronized void sendMessage(Message message) {
            if (out == null || message == null) {
                return;
            }
            try {
                out.writeObject(message);
                out.flush();
            } catch (Exception e) {
                // Write failures are handled by read-loop disconnect processing.
            }
        }

        @Override
        public void run() {
            try {
                out = new ObjectOutputStream(connection.getOutputStream());
                out.flush();
                in = new ObjectInputStream(connection.getInputStream());
                connection.setTcpNoDelay(true);
            } catch (Exception e) {
                callback.accept("Streams not open for client #" + count);
                removeClient(this);
                return;
            }

            while (true) {
                try {
                    Object raw = in.readObject();
                    if (!(raw instanceof Message)) {
                        continue;
                    }

                    Message msg = (Message) raw;
                    if (msg.type == Message.Type.LOGIN_REQUEST) {
                        handleLogin(msg);
                    } else if (msg.type == Message.Type.JOIN_QUEUE) {
                        handleJoinQueue();
                    } else if (msg.type == Message.Type.CHALLENGE_REQUEST) {
                        handleChallenge(msg);
                    } else if (msg.type == Message.Type.CHALLENGE_RESPONSE) {
                        handleChallengeResponse(msg);
                    } else if (msg.type == Message.Type.MOVE) {
                        handleMove(msg);
                    } else if (msg.type == Message.Type.CHAT) {
                        handleChat(msg);
                    } else if (msg.type == Message.Type.REMATCH_REQUEST) {
                        handleRematch(msg);
                    } else if (msg.type == Message.Type.REMATCH_DECLINE) {
                        handleRematchDecline(msg);
                    }
                } catch (Exception e) {
                    callback.accept("Connection closed for client #" + count);
                    removeClient(this);
                    Match match = getMatchForClient(this);
                    cleanupFinishedMatchIfBothGone(match);
                    break;
                }
            }
        }

        private void handleLogin(Message incoming) {
            String requested = incoming.sender == null ? "" : incoming.sender.trim();
            if (!isValidUsername(requested)) {
                sendMessage(Message.loginResponse(false, "Username must be 3-16 chars and use letters, numbers, or _.", ""));
                return;
            }

            synchronized (Server.this) {
                if (username != null) {
                    sendMessage(Message.loginResponse(false, "You are already logged in.", username));
                    return;
                }
                if (usersByName.containsKey(requested)) {
                    sendMessage(Message.loginResponse(false, "Username is already taken.", ""));
                    return;
                }
                username = requested;
                usersByName.put(username, this);
            }

            ensureRecordBucket(username);

            sendMessage(Message.loginResponse(true, "Login successful.", username));
            sendMessage(Message.system("Choose Join Queue or challenge a specific player."));
            callback.accept("User logged in: " + username);
            updateUserListForEveryone();
        }

        private void handleJoinQueue() {
            if (username == null) {
                sendMessage(Message.system("Please log in first."));
                return;
            }

            Match match = getMatchForClient(this);
            if (match != null) {
                if (!match.gameOver) {
                    sendMessage(Message.system("You cannot join the queue during an active match."));
                } else {
                    sendMessage(Message.system("Decline or complete rematch handling before joining the queue."));
                }
                return;
            }

            synchronized (Server.this) {
                if (pendingChallengeByChallenger.containsKey(username) || pendingChallengeByTarget.containsKey(username)) {
                    sendMessage(Message.system("Respond to or cancel your pending challenge before joining queue."));
                    return;
                }
            }

            enqueueForMatch(this);
        }

        private void handleChallenge(Message incoming) {
            if (username == null) {
                sendMessage(Message.system("Please log in first."));
                return;
            }

            String target = incoming.recipient == null ? "" : incoming.recipient.trim();
            if (target.isEmpty()) {
                sendMessage(Message.system("Pick a player to challenge."));
                return;
            }
            if (target.equals(username)) {
                sendMessage(Message.system("You cannot challenge yourself."));
                return;
            }

            ClientThread opponent;
            synchronized (Server.this) {
                if (matchId != null) {
                    sendMessage(Message.system("You cannot challenge while in a match."));
                    return;
                }

                if (pendingChallengeByChallenger.containsKey(username) || pendingChallengeByTarget.containsKey(username)) {
                    sendMessage(Message.system("You already have a pending challenge."));
                    return;
                }

                opponent = usersByName.get(target);
                if (opponent == null) {
                    sendMessage(Message.system("That player is no longer online."));
                    return;
                }
                if (opponent.matchId != null) {
                    sendMessage(Message.system("That player is already in a match."));
                    return;
                }

                if (pendingChallengeByChallenger.containsKey(target) || pendingChallengeByTarget.containsKey(target)) {
                    sendMessage(Message.system("That player already has a pending challenge."));
                    return;
                }

                waitingQueue.remove(this);
                pendingChallengeByChallenger.put(username, target);
                pendingChallengeByTarget.put(target, username);
            }

            sendMessage(Message.system("Challenge sent to " + target + "."));
            opponent.sendMessage(Message.challengeInvite(username, target, username + " challenged you. Accept or decline."));
            callback.accept("Challenge invite: " + username + " -> " + target);
            updateUserListForEveryone();
        }

        private void handleChallengeResponse(Message incoming) {
            if (username == null) {
                sendMessage(Message.system("Please log in first."));
                return;
            }

            boolean accepted = incoming.success;
            ClientThread challengerClient;
            String challengerName;

            synchronized (Server.this) {
                challengerName = pendingChallengeByTarget.get(username);
                if (challengerName == null) {
                    sendMessage(Message.system("No pending challenge to respond to."));
                    return;
                }

                if (incoming.sender != null && !incoming.sender.equals(username)) {
                    sendMessage(Message.system("Challenge response sender mismatch."));
                    return;
                }

                if (incoming.recipient != null && !incoming.recipient.isEmpty() && !incoming.recipient.equals(challengerName)) {
                    sendMessage(Message.system("Challenge response recipient mismatch."));
                    return;
                }

                pendingChallengeByTarget.remove(username);
                pendingChallengeByChallenger.remove(challengerName);
                challengerClient = usersByName.get(challengerName);
            }

            if (challengerClient == null || challengerClient.matchId != null || this.matchId != null) {
                sendMessage(Message.challengeResponse(username, challengerName, false, "Challenge could not start because a player is unavailable."));
                if (challengerClient != null) {
                    challengerClient.sendMessage(Message.challengeResponse(username, challengerName, false, "Challenge could not start because a player is unavailable."));
                }
                updateUserListForEveryone();
                return;
            }

            if (!accepted) {
                String text = username + " declined " + challengerName + "'s challenge.";
                sendMessage(Message.challengeResponse(username, challengerName, false, text));
                challengerClient.sendMessage(Message.challengeResponse(username, challengerName, false, text));
                callback.accept("Challenge declined: " + username + " vs " + challengerName);
                updateUserListForEveryone();
                return;
            }

            synchronized (Server.this) {
                waitingQueue.remove(this);
                waitingQueue.remove(challengerClient);
            }

            String text = username + " accepted " + challengerName + "'s challenge.";
            sendMessage(Message.challengeResponse(username, challengerName, true, text));
            challengerClient.sendMessage(Message.challengeResponse(username, challengerName, true, text));
            callback.accept("Challenge accepted: " + challengerName + " vs " + username);
            createMatch(challengerClient, this);
        }

        private void handleMove(Message incoming) {
            if (username == null) {
                sendMessage(Message.system("Please log in first."));
                return;
            }

            Match match = getMatchForClient(this);
            if (match == null || (incoming.matchId != null && !incoming.matchId.equals(match.id))) {
                sendMessage(Message.system("You are not currently in that match."));
                return;
            }

            if (match.gameOver) {
                sendMessage(Message.system("This match is over. Request a rematch to play again."));
                return;
            }

            String result = applyMove(match, username, incoming.fromRow, incoming.fromCol, incoming.toRow, incoming.toCol);
            if (result.startsWith("Move is")
                || result.startsWith("No piece")
                || result.startsWith("Player is")
                || result.startsWith("It is not")
                || result.startsWith("You can only")
                || result.startsWith("You must continue")
                || result.startsWith("Destination")
                || result.startsWith("Checkers")
                || result.startsWith("Capture move")
                || result.startsWith("This piece")
                || result.startsWith("A capture")
                || result.startsWith("Move distance")) {
                sendMessage(Message.system(result));
                return;
            }

            if (match.gameOver) {
                sendGameState(match, result + " Ask for a rematch to continue.");
            } else {
                sendGameState(match, result);
            }
        }

        private void handleChat(Message incoming) {
            if (username == null) {
                sendMessage(Message.system("Please log in before chatting."));
                return;
            }

            Match match = getMatchForClient(this);
            if (match == null || match.gameOver) {
                sendMessage(Message.system("Chat is only available during an active match."));
                return;
            }

            String opponent = match.getOpponent(username);
            if (opponent == null) {
                sendMessage(Message.system("Unable to find your opponent in this match."));
                return;
            }

            String target = incoming.recipient == null ? "" : incoming.recipient.trim();
            if (!opponent.equals(target)) {
                sendMessage(Message.system("Messages can only be sent to your current opponent."));
                return;
            }

            String text = incoming.text == null ? "" : incoming.text.trim();
            if (text.isEmpty()) {
                return;
            }

            Message chat = Message.chat(username, opponent, match.id, text);
            match.red.sendMessage(chat);
            match.black.sendMessage(chat);
            callback.accept("[" + match.id + "] chat " + username + " -> " + opponent + ": " + text);
        }

        private void handleRematch(Message incoming) {
            if (username == null) {
                sendMessage(Message.system("Please log in first."));
                return;
            }

            Match match = getMatchForClient(this);
            if (match == null || !match.id.equals(incoming.matchId)) {
                sendMessage(Message.system("Rematch request does not match your active game."));
                return;
            }

            if (!match.gameOver) {
                sendMessage(Message.system("Rematch is only available after the game ends."));
                return;
            }

            if (match.red.username.equals(username)) {
                match.redRematch = true;
            } else if (match.black.username.equals(username)) {
                match.blackRematch = true;
            }

            match.red.sendMessage(Message.rematchResponse(username, match.id, true, username + " wants a rematch."));
            match.black.sendMessage(Message.rematchResponse(username, match.id, true, username + " wants a rematch."));
            callback.accept("[" + match.id + "] rematch vote from " + username);

            if (match.redRematch && match.blackRematch) {
                match.resetForRematch();
                match.red.sendMessage(Message.matchFound(match.id, match.black.username, "RED", match.copyBoard(), match.turnColor));
                match.black.sendMessage(Message.matchFound(match.id, match.red.username, "BLACK", match.copyBoard(), match.turnColor));
                sendGameState(match, "Rematch started. RED moves first.");
                callback.accept("[" + match.id + "] rematch started");
            }
        }

        private void handleRematchDecline(Message incoming) {
            if (username == null) {
                sendMessage(Message.system("Please log in first."));
                return;
            }

            Match match = getMatchForClient(this);
            if (match == null || !match.id.equals(incoming.matchId)) {
                sendMessage(Message.system("Rematch decline does not match your active game."));
                return;
            }

            if (!match.gameOver) {
                sendMessage(Message.system("You can decline rematch only after the game ends."));
                return;
            }

            String text = username + " declined the rematch. Both players are now free to join queue or challenge.";
            match.red.sendMessage(Message.rematchResponse(username, match.id, false, text));
            match.black.sendMessage(Message.rematchResponse(username, match.id, false, text));
            dissolveFinishedMatch(match, text);
        }
    }

    static class Match {

        private final String id;
        private ClientThread red;
        private ClientThread black;

        private int[][] board;
        private String turnColor;
        private boolean gameOver;
        private String winner;
        private int nonCapturePly;
        private int forcedRow;
        private int forcedCol;

        private boolean redRematch;
        private boolean blackRematch;
        private boolean statsRecorded;

        Match(String id, ClientThread red, ClientThread black) {
            this.id = id;
            this.red = red;
            this.black = black;
            resetBoard();
        }

        private void resetBoard() {
            this.board = initialBoard();
            this.turnColor = "RED";
            this.gameOver = false;
            this.winner = "";
            this.nonCapturePly = 0;
            this.forcedRow = -1;
            this.forcedCol = -1;
            this.redRematch = false;
            this.blackRematch = false;
            this.statsRecorded = false;
        }

        private void resetForRematch() {
            ClientThread oldRed = red;
            red = black;
            black = oldRed;

            if (red != null) {
                red.matchId = id;
            }
            if (black != null) {
                black.matchId = id;
            }

            resetBoard();
        }

        private String getOpponent(String username) {
            if (red != null && red.username.equals(username)) {
                return black == null ? null : black.username;
            }
            if (black != null && black.username.equals(username)) {
                return red == null ? null : red.username;
            }
            return null;
        }

        private String getColorForPlayer(String username) {
            if (red != null && red.username.equals(username)) {
                return "RED";
            }
            if (black != null && black.username.equals(username)) {
                return "BLACK";
            }
            return null;
        }

        private int[][] copyBoard() {
            int[][] copy = new int[8][8];
            for (int row = 0; row < 8; row++) {
                System.arraycopy(board[row], 0, copy[row], 0, 8);
            }
            return copy;
        }

        private static int[][] initialBoard() {
            int[][] grid = new int[8][8];
            for (int row = 0; row < 8; row++) {
                for (int col = 0; col < 8; col++) {
                    if ((row + col) % 2 == 0) {
                        continue;
                    }
                    if (row <= 2) {
                        grid[row][col] = -1;
                    } else if (row >= 5) {
                        grid[row][col] = 1;
                    }
                }
            }
            return grid;
        }
    }

    static class HeadToHeadRecord {

        private int wins;
        private int losses;
        private int streak;

        private void recordWin() {
            wins++;
            if (streak >= 0) {
                streak++;
            } else {
                streak = 1;
            }
        }

        private void recordLoss() {
            losses++;
            if (streak <= 0) {
                streak--;
            } else {
                streak = -1;
            }
        }

        private String getStreakLabel() {
            if (streak > 0) {
                return "W" + streak;
            }
            if (streak < 0) {
                return "L" + (-streak);
            }
            return "-";
        }
    }
}

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

public class GuiClient extends Application {

    private TextField usernameField;
    private Button connectButton;
    private Label loginStatusLabel;

    private Label headerStatus;
    private Label turnStatus;
    private Label colorStatus;
    private Label matchStatus;

    private ListView<String> activityLog;
    private ListView<String> usersList;
    private ListView<String> recordsList;
    private TextField chatField;
    private Button chatButton;
    private Button joinQueueButton;
    private Button challengeButton;
    private Button acceptChallengeButton;
    private Button declineChallengeButton;
    private Button rematchButton;
    private Button declineRematchButton;

    private final StackPane[][] boardCells = new StackPane[8][8];
    private final Rectangle[][] highlights = new Rectangle[8][8];

    private HashMap<String, Scene> sceneMap;
    private Client clientConnection;
    private Stage primaryStage;

    private String activeUsername;
    private String activeMatchId;
    private String opponentName;
    private String myColor;
    private String currentTurnColor;
    private int[][] currentBoard;
    private boolean matchOver;
    private String incomingChallengeFrom;

    private int selectedRow = -1;
    private int selectedCol = -1;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage primaryStage) {
        this.primaryStage = primaryStage;
        sceneMap = new HashMap<String, Scene>();
        sceneMap.put("login", createLoginGui(primaryStage));
        sceneMap.put("client", createClientGui());

        primaryStage.setOnCloseRequest((WindowEvent t) -> {
            if (clientConnection != null) {
                clientConnection.closeConnection();
            }
            Platform.exit();
            System.exit(0);
        });

        primaryStage.setScene(sceneMap.get("login"));
        primaryStage.setTitle("Checkers Client");
        primaryStage.show();
    }

    private Scene createLoginGui(Stage primaryStage) {
        Label title = new Label("Checkers Arena");
        title.setStyle("-fx-font-size: 30px; -fx-font-weight: bold; -fx-text-fill: #17354f;");

        Label subtitle = new Label("Pick a unique username, then join queue or send/accept a challenge");
        subtitle.setStyle("-fx-font-size: 14px; -fx-text-fill: #3b4e5f;");

        usernameField = new TextField();
        usernameField.setPromptText("Username (3-16 chars, letters/numbers/_)");
        usernameField.setMaxWidth(360);
        usernameField.setOnAction(e -> connectToServer(primaryStage));

        connectButton = new Button("Connect");
        connectButton.setMinWidth(140);
        connectButton.setStyle("-fx-background-color: #1f7a8c; -fx-text-fill: white; -fx-font-weight: bold;");
        connectButton.setOnAction(e -> connectToServer(primaryStage));

        loginStatusLabel = new Label(" ");
        loginStatusLabel.setStyle("-fx-text-fill: #9b3d2f;");

        VBox loginBox = new VBox(12, title, subtitle, usernameField, connectButton, loginStatusLabel);
        loginBox.setAlignment(Pos.CENTER);
        loginBox.setPadding(new Insets(28));

        BorderPane shell = new BorderPane();
        shell.setCenter(loginBox);
        shell.setStyle("-fx-background-color: linear-gradient(to bottom right, #f4f8fb, #dceaf3);");

        return new Scene(shell, 920, 620);
    }

    private Scene createClientGui() {
        headerStatus = new Label("Not connected");
        headerStatus.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #17354f;");

        turnStatus = new Label("Turn: -");
        colorStatus = new Label("Your color: -");
        matchStatus = new Label("Waiting for match...");

        HBox topBar = new HBox(20, headerStatus, colorStatus, turnStatus, matchStatus);
        topBar.setPadding(new Insets(10));
        topBar.setStyle("-fx-background-color: #e8f2f7; -fx-border-color: #c8dce8; -fx-border-width: 0 0 1 0;");

        GridPane boardGrid = new GridPane();
        boardGrid.setHgap(0);
        boardGrid.setVgap(0);
        boardGrid.setStyle("-fx-border-color: #243949; -fx-border-width: 2;");

        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                StackPane cell = createBoardCell(row, col);
                boardCells[row][col] = cell;
                boardGrid.add(cell, col, row);
            }
        }

        VBox boardContainer = new VBox(8, boardGrid);
        boardContainer.setPadding(new Insets(12));
        boardContainer.setAlignment(Pos.CENTER);

        activityLog = new ListView<String>();
        activityLog.setPrefHeight(220);

        usersList = new ListView<String>();
        usersList.setPrefHeight(200);

        recordsList = new ListView<String>();
        recordsList.setPrefHeight(150);

        chatField = new TextField();
        chatField.setPromptText("Send a message to your current opponent");
        chatField.setOnAction(e -> sendMatchChat());

        chatButton = new Button("Send");
        chatButton.setOnAction(e -> sendMatchChat());

        rematchButton = new Button("Request Rematch");
        rematchButton.setStyle("-fx-background-color: #f4a261; -fx-text-fill: #1f2933; -fx-font-weight: bold;");
        rematchButton.setDisable(true);
        rematchButton.setOnAction(e -> requestRematch());

        declineRematchButton = new Button("Decline Rematch");
        declineRematchButton.setStyle("-fx-background-color: #e76f51; -fx-text-fill: white; -fx-font-weight: bold;");
        declineRematchButton.setDisable(true);
        declineRematchButton.setOnAction(e -> declineRematch());

        joinQueueButton = new Button("Join Queue");
        joinQueueButton.setStyle("-fx-background-color: #2a9d8f; -fx-text-fill: white; -fx-font-weight: bold;");
        joinQueueButton.setDisable(true);
        joinQueueButton.setOnAction(e -> joinQueue());

        challengeButton = new Button("Challenge Selected");
        challengeButton.setStyle("-fx-background-color: #264653; -fx-text-fill: white; -fx-font-weight: bold;");
        challengeButton.setDisable(true);
        challengeButton.setOnAction(e -> challengeSelectedPlayer());

        acceptChallengeButton = new Button("Accept Challenge");
        acceptChallengeButton.setStyle("-fx-background-color: #2b9348; -fx-text-fill: white; -fx-font-weight: bold;");
        acceptChallengeButton.setDisable(true);
        acceptChallengeButton.setOnAction(e -> respondToChallenge(true));

        declineChallengeButton = new Button("Decline Challenge");
        declineChallengeButton.setStyle("-fx-background-color: #bc4749; -fx-text-fill: white; -fx-font-weight: bold;");
        declineChallengeButton.setDisable(true);
        declineChallengeButton.setOnAction(e -> respondToChallenge(false));

        HBox chatRow = new HBox(8, chatField, chatButton);
        HBox.setHgrow(chatField, Priority.ALWAYS);

        HBox matchmakingRow = new HBox(8, joinQueueButton, challengeButton);
        HBox challengeInviteRow = new HBox(8, acceptChallengeButton, declineChallengeButton);
        HBox rematchRow = new HBox(8, rematchButton, declineRematchButton);
        HBox.setHgrow(joinQueueButton, Priority.ALWAYS);
        HBox.setHgrow(challengeButton, Priority.ALWAYS);
        HBox.setHgrow(acceptChallengeButton, Priority.ALWAYS);
        HBox.setHgrow(declineChallengeButton, Priority.ALWAYS);
        HBox.setHgrow(rematchButton, Priority.ALWAYS);
        HBox.setHgrow(declineRematchButton, Priority.ALWAYS);

        Label usersTitle = new Label("Online Players");
        usersTitle.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");
        Label recordsTitle = new Label("Your Head-to-Head");
        recordsTitle.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");
        Label activityTitle = new Label("Match Feed");
        activityTitle.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        VBox sidePanel = new VBox(10, usersTitle, usersList, matchmakingRow, challengeInviteRow, recordsTitle, recordsList, activityTitle, activityLog, chatRow, rematchRow);
        sidePanel.setPadding(new Insets(12));
        sidePanel.setPrefWidth(350);
        sidePanel.setStyle("-fx-background-color: #f7fbfd; -fx-border-color: #d5e5ee; -fx-border-width: 0 0 0 1;");

        BorderPane root = new BorderPane();
        root.setTop(topBar);
        root.setCenter(boardContainer);
        root.setRight(sidePanel);
        root.setStyle("-fx-background-color: #f0f7fb; -fx-font-family: 'Georgia';");

        refreshActionButtons();

        return new Scene(root, 1180, 720);
    }

    private StackPane createBoardCell(int row, int col) {
        Rectangle background = new Rectangle(68, 68);
        boolean darkSquare = (row + col) % 2 == 1;
        background.setFill(darkSquare ? Color.web("#375a7f") : Color.web("#cfd9df"));

        Rectangle highlight = new Rectangle(68, 68);
        highlight.setFill(Color.TRANSPARENT);
        highlight.setStrokeWidth(3);
        highlight.setMouseTransparent(true);
        highlights[row][col] = highlight;

        StackPane cell = new StackPane(background, highlight);
        cell.setOnMouseClicked(e -> onBoardCellClicked(row, col));
        return cell;
    }

    private void connectToServer(Stage primaryStage) {
        String chosenName = usernameField.getText() == null ? "" : usernameField.getText().trim();
        if (chosenName.isEmpty()) {
            loginStatusLabel.setText("Username is required.");
            return;
        }

        connectButton.setDisable(true);
        loginStatusLabel.setText("Connecting...");

        resetGameState();
        activeUsername = chosenName;

        clientConnection = new Client(this::handleIncomingMessage);
        clientConnection.start();

        Thread waitThread = new Thread(() -> {
            int attempts = 0;
            while (attempts < 30 && !clientConnection.isConnectedToServer()) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    break;
                }
                attempts++;
            }

            if (!clientConnection.isConnectedToServer()) {
                Platform.runLater(() -> {
                    connectButton.setDisable(false);
                    loginStatusLabel.setText("Could not connect to server.");
                });
                return;
            }

            clientConnection.sendLogin(activeUsername);
            Platform.runLater(() -> {
                loginStatusLabel.setText("Connected. Waiting for login approval...");
            });
        });
        waitThread.setDaemon(true);
        waitThread.start();
    }

    private void resetGameState() {
        activeMatchId = "";
        opponentName = "";
        myColor = "";
        currentTurnColor = "";
        currentBoard = null;
        selectedRow = -1;
        selectedCol = -1;
        matchOver = false;
        incomingChallengeFrom = "";

        if (activityLog != null) {
            activityLog.getItems().clear();
        }
        if (usersList != null) {
            usersList.getItems().clear();
        }
        if (recordsList != null) {
            recordsList.getItems().clear();
        }

        refreshBoard();
        refreshActionButtons();
    }

    private void refreshActionButtons() {
        boolean loggedIn = activeUsername != null && !activeUsername.isEmpty();
        boolean hasMatch = activeMatchId != null && !activeMatchId.isEmpty();
        boolean activeGame = hasMatch && !matchOver;
        boolean finishedGame = hasMatch && matchOver;
        boolean hasIncomingChallenge = incomingChallengeFrom != null && !incomingChallengeFrom.isEmpty();

        if (joinQueueButton != null) {
            joinQueueButton.setDisable(!loggedIn || hasMatch || hasIncomingChallenge);
        }
        if (challengeButton != null) {
            challengeButton.setDisable(!loggedIn || hasMatch || hasIncomingChallenge);
        }
        if (acceptChallengeButton != null) {
            acceptChallengeButton.setDisable(!loggedIn || hasMatch || !hasIncomingChallenge);
        }
        if (declineChallengeButton != null) {
            declineChallengeButton.setDisable(!loggedIn || hasMatch || !hasIncomingChallenge);
        }
        if (rematchButton != null) {
            rematchButton.setDisable(!finishedGame);
        }
        if (declineRematchButton != null) {
            declineRematchButton.setDisable(!finishedGame);
        }

        if (chatField != null) {
            chatField.setDisable(!activeGame);
        }
        if (chatButton != null) {
            chatButton.setDisable(!activeGame);
        }
    }

    private String selectedUsernameFromUserList() {
        if (usersList == null || usersList.getSelectionModel() == null) {
            return "";
        }

        String selected = usersList.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return "";
        }

        int statusStart = selected.indexOf(" (");
        if (statusStart > 0) {
            return selected.substring(0, statusStart).trim();
        }
        return selected.trim();
    }

    private void joinQueue() {
        if (clientConnection == null || activeUsername == null || activeUsername.isEmpty()) {
            return;
        }

        clientConnection.sendJoinQueue(activeUsername);
        appendActivity("Requested to join matchmaking queue.");
    }

    private void challengeSelectedPlayer() {
        if (clientConnection == null || activeUsername == null || activeUsername.isEmpty()) {
            return;
        }

        if (incomingChallengeFrom != null && !incomingChallengeFrom.isEmpty()) {
            appendActivity("Respond to your incoming challenge first.");
            return;
        }

        String target = selectedUsernameFromUserList();
        if (target.isEmpty()) {
            appendActivity("Select a player from Online Players to challenge.");
            return;
        }
        if (target.equals(activeUsername)) {
            appendActivity("You cannot challenge yourself.");
            return;
        }

        clientConnection.sendChallengeRequest(activeUsername, target);
        appendActivity("Challenge sent to " + target + ".");
    }

    private void respondToChallenge(boolean accepted) {
        if (clientConnection == null || activeUsername == null || activeUsername.isEmpty()) {
            return;
        }

        String challenger = incomingChallengeFrom == null ? "" : incomingChallengeFrom;
        if (challenger.isEmpty()) {
            appendActivity("No pending challenge to respond to.");
            return;
        }

        clientConnection.sendChallengeResponse(activeUsername, challenger, accepted);
        if (accepted) {
            appendActivity("Accepted challenge from " + challenger + ".");
        } else {
            appendActivity("Declined challenge from " + challenger + ".");
        }
        incomingChallengeFrom = "";
        refreshActionButtons();
    }

    private void onBoardCellClicked(int row, int col) {
        if (activeMatchId == null || activeMatchId.isEmpty() || currentBoard == null) {
            return;
        }

        if (!myColor.equals(currentTurnColor)) {
            appendActivity("Wait for your turn.");
            return;
        }

        int piece = currentBoard[row][col];
        boolean ownPiece = ("RED".equals(myColor) && piece > 0) || ("BLACK".equals(myColor) && piece < 0);

        if (selectedRow < 0 && ownPiece) {
            selectedRow = row;
            selectedCol = col;
            refreshHighlights();
            return;
        }

        if (selectedRow >= 0) {
            if (ownPiece) {
                selectedRow = row;
                selectedCol = col;
                refreshHighlights();
                return;
            }

            clientConnection.sendMove(activeUsername, activeMatchId, selectedRow, selectedCol, row, col);
            selectedRow = -1;
            selectedCol = -1;
            refreshHighlights();
        }
    }

    private void refreshBoard() {
        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                StackPane cell = boardCells[row][col];
                if (cell == null) {
                    continue;
                }

                if (cell.getChildren().size() > 2) {
                    cell.getChildren().remove(2, cell.getChildren().size());
                }

                if (currentBoard == null) {
                    continue;
                }

                int value = currentBoard[row][col];
                if (value == 0) {
                    continue;
                }

                Circle piece = new Circle(22);
                piece.setStroke(Color.web("#111827"));
                piece.setStrokeWidth(1.4);
                piece.setFill(value > 0 ? Color.web("#cf2f2f") : Color.web("#111827"));
                cell.getChildren().add(piece);

                if (Math.abs(value) == 2) {
                    Label king = new Label("K");
                    king.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: #f6d365;");
                    cell.getChildren().add(king);
                }
            }
        }

        refreshHighlights();
    }

    private void refreshHighlights() {
        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                Rectangle marker = highlights[row][col];
                if (marker == null) {
                    continue;
                }
                if (row == selectedRow && col == selectedCol) {
                    marker.setStroke(Color.web("#f6bd60"));
                } else {
                    marker.setStroke(Color.TRANSPARENT);
                }
            }
        }
    }

    private void sendMatchChat() {
        String text = chatField.getText() == null ? "" : chatField.getText().trim();
        if (text.isEmpty() || clientConnection == null) {
            return;
        }

        if (activeMatchId == null || activeMatchId.isEmpty() || opponentName == null || opponentName.isEmpty()) {
            appendActivity("Chat is available only during an active match.");
            return;
        }

        clientConnection.sendMatchChat(activeUsername, opponentName, activeMatchId, text);
        chatField.clear();
    }

    private void requestRematch() {
        if (clientConnection == null || activeMatchId == null || activeMatchId.isEmpty()) {
            return;
        }
        clientConnection.sendRematchRequest(activeUsername, activeMatchId);
        appendActivity("Rematch request sent.");
    }

    private void declineRematch() {
        if (clientConnection == null || activeMatchId == null || activeMatchId.isEmpty()) {
            return;
        }

        clientConnection.sendRematchDecline(activeUsername, activeMatchId);
        appendActivity("Rematch declined.");
    }

    private void clearFinishedMatchState() {
        activeMatchId = "";
        opponentName = "";
        myColor = "";
        currentTurnColor = "";
        currentBoard = null;
        matchOver = false;
        selectedRow = -1;
        selectedCol = -1;

        colorStatus.setText("Your color: -");
        turnStatus.setText("Turn: -");
        matchStatus.setText("No active match");
        incomingChallengeFrom = "";
        refreshBoard();
        refreshActionButtons();
    }

    private void appendActivity(String line) {
        activityLog.getItems().add(line);
        if (!activityLog.getItems().isEmpty()) {
            activityLog.scrollTo(activityLog.getItems().size() - 1);
        }
    }

    private void refreshHeadToHead(List<String> allRecords) {
        if (recordsList == null) {
            return;
        }

        if (activeUsername == null || activeUsername.isEmpty()) {
            recordsList.getItems().clear();
            return;
        }

        String prefix = activeUsername + " -> ";
        List<String> mine = new ArrayList<String>();
        if (allRecords != null) {
            for (String line : allRecords) {
                if (line != null && line.startsWith(prefix)) {
                    mine.add(line.substring(prefix.length()));
                }
            }
        }

        if (mine.isEmpty()) {
            mine.add("No completed records yet.");
        }

        recordsList.getItems().setAll(mine);
    }

    private void handleIncomingMessage(Message message) {
        Platform.runLater(() -> {
            if (message.type == Message.Type.SYSTEM) {
                appendActivity("[System] " + message.text);
                return;
            }

            if (message.type == Message.Type.LOGIN_RESPONSE) {
                if (!message.success) {
                    headerStatus.setText("Login failed");
                    connectButton.setDisable(false);
                    loginStatusLabel.setText(message.text);
                    if (clientConnection != null) {
                        clientConnection.closeConnection();
                        clientConnection = null;
                    }
                    return;
                }

                activeUsername = message.recipient;
                connectButton.setDisable(false);
                loginStatusLabel.setText(" ");
                primaryStage.setScene(sceneMap.get("client"));
                headerStatus.setText("Logged in as " + activeUsername + ". Choose queue or challenge.");
                appendActivity("[Login] " + message.text);
                refreshActionButtons();
                return;
            }

            if (message.type == Message.Type.USER_LIST) {
                usersList.getItems().setAll(message.users);
                return;
            }

            if (message.type == Message.Type.SERVER_STATE) {
                refreshHeadToHead(message.records);
                return;
            }

            if (message.type == Message.Type.MATCH_FOUND) {
                activeMatchId = message.matchId;
                opponentName = message.recipient;
                myColor = message.color;
                currentTurnColor = message.turn;
                currentBoard = message.board;
                matchOver = false;
                incomingChallengeFrom = "";
                selectedRow = -1;
                selectedCol = -1;
                refreshBoard();

                colorStatus.setText("Your color: " + myColor);
                turnStatus.setText("Turn: " + currentTurnColor);
                matchStatus.setText("Match " + activeMatchId + " vs " + opponentName);
                headerStatus.setText("Logged in as " + activeUsername);
                appendActivity("Matched with " + opponentName + " in " + activeMatchId + ".");
                refreshActionButtons();
                return;
            }

            if (message.type == Message.Type.GAME_STATE) {
                if (message.matchId != null && !message.matchId.isEmpty()) {
                    activeMatchId = message.matchId;
                }
                currentTurnColor = message.turn;
                if (message.board != null) {
                    currentBoard = message.board;
                }
                turnStatus.setText("Turn: " + currentTurnColor);
                refreshBoard();

                if (message.text != null && !message.text.isEmpty()) {
                    appendActivity("[Game] " + message.text);
                }

                matchOver = message.gameOver;
                if (message.gameOver) {
                    if ("DRAW".equals(message.winner)) {
                        matchStatus.setText("Result: Draw");
                    } else {
                        matchStatus.setText("Winner: " + message.winner);
                    }
                }
                refreshActionButtons();
                return;
            }

            if (message.type == Message.Type.CHAT) {
                appendActivity("[Chat] " + message.sender + ": " + message.text);
                return;
            }

            if (message.type == Message.Type.CHALLENGE_REQUEST) {
                if (activeMatchId != null && !activeMatchId.isEmpty()) {
                    return;
                }

                incomingChallengeFrom = message.sender == null ? "" : message.sender;
                if (incomingChallengeFrom.isEmpty()) {
                    return;
                }

                appendActivity("[Challenge] " + incomingChallengeFrom + " challenged you.");
                matchStatus.setText("Challenge from " + incomingChallengeFrom);
                refreshActionButtons();
                return;
            }

            if (message.type == Message.Type.CHALLENGE_RESPONSE) {
                appendActivity("[Challenge] " + message.text);

                if (activeUsername != null && activeUsername.equals(message.sender)) {
                    incomingChallengeFrom = "";
                }

                if (!message.success && activeMatchId != null && activeMatchId.isEmpty()) {
                    matchStatus.setText("No active match");
                }

                refreshActionButtons();
                return;
            }

            if (message.type == Message.Type.REMATCH_RESPONSE) {
                appendActivity("[Rematch] " + message.text);
                if (!message.success && message.text != null && message.text.contains("declined the rematch")) {
                    clearFinishedMatchState();
                }
                return;
            }
        });
    }
}

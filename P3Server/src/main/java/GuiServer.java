import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

public class GuiServer extends Application {

    private ListView<String> eventLog;
    private ListView<String> usersList;
    private ListView<String> matchesList;
    private ListView<String> recordsList;

    private Label statusLabel;
    private Label queueLabel;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage primaryStage) {
        eventLog = new ListView<String>();
        eventLog.setPrefHeight(520);

        usersList = new ListView<String>();
        usersList.setPrefHeight(180);
        matchesList = new ListView<String>();
        matchesList.setPrefHeight(180);
        recordsList = new ListView<String>();
        recordsList.setPrefHeight(220);

        statusLabel = new Label("Server starting...");
        statusLabel.setStyle("-fx-font-size: 13px; -fx-text-fill: #1f2933;");

        queueLabel = new Label("Queue: 0");
        queueLabel.setStyle("-fx-font-size: 13px; -fx-text-fill: #1f2933;");

        new Server(data -> Platform.runLater(() -> {
            if (data instanceof Message) {
                Message message = (Message) data;
                if (message.type == Message.Type.SERVER_STATE) {
                    usersList.getItems().setAll(message.users);
                    matchesList.getItems().setAll(message.matches);
                    recordsList.getItems().setAll(message.records);
                    statusLabel.setText("Users: " + message.users.size() + " | Matches: " + message.matches.size());
                    queueLabel.setText("Queue: " + message.waitingCount);
                }
            } else {
                eventLog.getItems().add(data.toString());
                if (!eventLog.getItems().isEmpty()) {
                    eventLog.scrollTo(eventLog.getItems().size() - 1);
                }
            }
        }));

        BorderPane root = createServerGui();

        primaryStage.setOnCloseRequest((WindowEvent t) -> {
            Platform.exit();
            System.exit(0);
        });

        primaryStage.setScene(new Scene(root, 1260, 760));
        primaryStage.setTitle("Checkers Server");
        primaryStage.show();
    }

    private BorderPane createServerGui() {
        BorderPane root = new BorderPane();
        root.setPadding(new Insets(14));
        root.setStyle("-fx-background-color: linear-gradient(to bottom right, #f8fbfd, #e6f0f6); -fx-font-family: 'Georgia';");

        Label title = new Label("Checkers Server Console");
        title.setStyle("-fx-font-size: 24px; -fx-font-weight: bold; -fx-text-fill: #17354f;");

        HBox topBar = new HBox(18, title, statusLabel, queueLabel);
        topBar.setPadding(new Insets(0, 0, 12, 0));

        Label usersTitle = new Label("Connected Players");
        usersTitle.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        Label matchesTitle = new Label("Active Matches");
        matchesTitle.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        Label recordsTitle = new Label("Head-to-Head Records");
        recordsTitle.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        VBox leftCol = new VBox(8, usersTitle, usersList, matchesTitle, matchesList, recordsTitle, recordsList);
        leftCol.setPadding(new Insets(12));
        leftCol.setPrefWidth(420);
        leftCol.setStyle("-fx-background-color: #ffffff; -fx-border-color: #cfe0ea; -fx-border-width: 1;");

        Label logTitle = new Label("Activity Log");
        logTitle.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        VBox centerCol = new VBox(8, logTitle, eventLog);
        centerCol.setPadding(new Insets(12));
        centerCol.setStyle("-fx-background-color: #ffffff; -fx-border-color: #cfe0ea; -fx-border-width: 1;");
        HBox.setHgrow(centerCol, Priority.ALWAYS);

        HBox body = new HBox(12, leftCol, centerCol);

        root.setTop(topBar);
        root.setCenter(body);
        return root;
    }
}

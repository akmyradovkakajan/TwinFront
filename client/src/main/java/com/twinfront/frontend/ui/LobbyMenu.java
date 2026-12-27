
package com.twinfront.frontend.ui;

import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

public class LobbyMenu {

    private final SceneManager sceneManager;

    public LobbyMenu(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
    }

    public Parent createView() {

        Label title = new Label("MULTIPLAYER");

        title.setStyle(
                "-fx-font-size: 40px;" +
                        "-fx-font-weight: bold;" +
                        "-fx-text-fill: #E6C78C;"
        );

        Button createRoom = new Button("CREATE ROOM");

        TextField roomCode = new TextField();
        roomCode.setPromptText("Enter Room Code");
        roomCode.setMaxWidth(240);

        Button joinRoom = new Button("JOIN ROOM");
        Button back = new Button("BACK");

        Button preview = new Button("FRONTEND PREVIEW");

preview.setPrefSize(240, 45);

preview.setOnAction(event ->
        sceneManager.showGameScreen()
);

        Label status = new Label();

        status.setStyle("-fx-text-fill: white;");

        createRoom.setPrefSize(240, 45);
        joinRoom.setPrefSize(240, 45);
        back.setPrefSize(240, 45);

        createRoom.setOnAction(event ->
                status.setText("Networking not connected yet.")
        );

        joinRoom.setOnAction(event -> {

            if (roomCode.getText().isBlank()) {
                status.setText("Please enter a Room Code.");
            } else {
                status.setText("Networking not connected yet.");
            }

        });

        back.setOnAction(event ->
                sceneManager.showMainMenu()
        );

        VBox root = new VBox(
        20,
        title,
        createRoom,
        roomCode,
        joinRoom,
        preview,
        back,
        status
);

        root.setAlignment(Pos.CENTER);
        root.setStyle("-fx-background-color: #171C23;");

        return root;
    }
}

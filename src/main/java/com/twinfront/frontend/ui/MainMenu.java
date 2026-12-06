
package com.twinfront.frontend.ui;

import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

public class MainMenu {

    private final SceneManager sceneManager;

    public MainMenu(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
    }

    public Parent createView() {

        Label team = new Label("ONE VISION");

        team.setStyle(
                "-fx-font-size: 18px;" +
                        "-fx-text-fill: #BCA77D;"
        );

        Label title = new Label("LORDS OF VICTORY");

        title.setStyle(
                "-fx-font-size: 48px;" +
                        "-fx-font-weight: bold;" +
                        "-fx-text-fill: #E6C78C;"
        );

        Label subtitle = new Label(
                "Build. Command. Conquer."
        );

        subtitle.setStyle(
                "-fx-font-size: 18px;" +
                        "-fx-text-fill: #BCA77D;"
        );

        Button startButton = createButton("START GAME");
        Button settingsButton = createButton("SETTINGS");
        Button exitButton = createButton("EXIT GAME");

        startButton.setOnAction(event ->
                sceneManager.showLobbyMenu()
        );

        settingsButton.setOnAction(event -> {
            Alert alert = new Alert(
                    Alert.AlertType.INFORMATION
            );
            alert.setTitle("Settings");
            alert.setHeaderText(null);
            alert.setContentText(
                    "Settings will be available later."
            );
            alert.showAndWait();
        });

        exitButton.setOnAction(event ->
                sceneManager.exitGame()
        );

        VBox root = new VBox(
                22,
                team,
                title,
                subtitle,
                startButton,
                settingsButton,
                exitButton
        );

        root.setAlignment(Pos.CENTER);
        root.setStyle("-fx-background-color: #171C23;");

        return root;
    }

    private Button createButton(String text) {

        Button button = new Button(text);

        button.setPrefSize(240, 50);

        button.setStyle(
                "-fx-background-color: #30291F;" +
                        "-fx-text-fill: #E6C78C;" +
                        "-fx-font-size: 16px;" +
                        "-fx-font-weight: bold;" +
                        "-fx-border-color: #B59A61;" +
                        "-fx-border-width: 1px;" +
                        "-fx-cursor: hand;"
        );

        return button;
    }
}

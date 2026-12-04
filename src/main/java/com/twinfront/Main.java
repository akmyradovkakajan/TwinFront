
package com.twinfront;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

public class Main extends Application {

    @Override
    public void start(Stage stage) {

        Label title = new Label("LORDS OF VICTORY");

        title.setStyle(
                "-fx-font-size: 48px;" +
                        "-fx-font-weight: bold;" +
                        "-fx-text-fill: #E6C78C;"
        );

        StackPane root = new StackPane(title);

        root.setStyle("-fx-background-color: #171C23;");

        Scene scene = new Scene(root, 1280, 720);

        stage.setTitle("Lords of Victory");
        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}

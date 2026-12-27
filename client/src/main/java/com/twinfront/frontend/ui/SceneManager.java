
package com.twinfront.frontend.ui;

import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class SceneManager {

    private final Stage stage;

    public SceneManager(Stage stage) {
        this.stage = stage;
    }

    public void showMainMenu() {
        MainMenu menu = new MainMenu(this);
        showScene(menu.createView());
    }

    public void showLobbyMenu() {
        LobbyMenu lobby = new LobbyMenu(this);
        showScene(lobby.createView());
    }

    public void showGameScreen() {
    GameScreen gameScreen = new GameScreen(this);
    showScene(gameScreen.createView());
}

    private void showScene(Parent root) {

        if (stage.getScene() == null) {
            stage.setScene(new Scene(root, 1280, 720));
        } else {
            stage.getScene().setRoot(root);
        }

        stage.show();
    }

    public void exitGame() {
        stage.close();
    }
}

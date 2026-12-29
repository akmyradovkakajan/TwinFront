
package com.twinfront.frontend.ui;

import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class SceneManager {

    private final Stage stage;
    private Runnable sessionCleanup = () -> {};

    public SceneManager(Stage stage) {
        this.stage = stage;
        stage.setOnCloseRequest(event -> closeSession());
    }

    public void showMainMenu() {
        closeSession();
        MainMenu menu = new MainMenu(this);
        showScene(menu.createView());
    }

    public void showLobbyMenu() { showLobbyMenu(LobbyMenu.Entry.DEFAULT); }

    public void showLobbyMenu(LobbyMenu.Entry entry) {
        closeSession();
        LobbyMenu lobby = new LobbyMenu(this,entry);
        showScene(lobby.createView());
    }

    public void showGameScreen() {
        closeSession();
    GameScreen gameScreen = new GameScreen(this);
    showScene(gameScreen.createView());
}

    public void showLiveGameScreen(LiveGameScreen screen) {
        showScene(screen.createView());
    }

    public void setSessionCleanup(Runnable cleanup) { sessionCleanup = cleanup; }
    private void closeSession() {
        Runnable cleanup = sessionCleanup;
        sessionCleanup = () -> {};
        cleanup.run();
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
        closeSession();
        stage.close();
    }
}

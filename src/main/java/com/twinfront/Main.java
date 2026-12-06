
package com.twinfront;

import com.twinfront.frontend.ui.SceneManager;
import javafx.application.Application;
import javafx.stage.Stage;

public class Main extends Application {

    @Override
    public void start(Stage stage) {

        stage.setTitle("Lords of Victory");
        stage.setMinWidth(960);
        stage.setMinHeight(540);

        SceneManager sceneManager =
                new SceneManager(stage);

        sceneManager.showMainMenu();
    }

    public static void main(String[] args) {
        launch(args);
    }
}


package com.twinfront;

import com.twinfront.frontend.ui.SceneManager;
import javafx.application.Application;
import javafx.stage.Stage;

public class Main extends Application {

    @Override
    public void start(Stage stage) {

        stage.setTitle("Lords Of Kings");
        stage.setMinWidth(960);
        stage.setMinHeight(540);

        String benchmark=System.getenv("LOK_RENDER_BENCHMARK");
        if("1".equals(benchmark)||"smoke".equals(benchmark)){
            try{new com.twinfront.frontend.ui.RenderBenchmarkScreen(stage,"smoke".equals(benchmark)).show();}
            catch(Exception ex){throw new IllegalStateException("Stage12B official render benchmark could not start",ex);}
            return;
        }

        SceneManager sceneManager =
                new SceneManager(stage);

        sceneManager.showMainMenu();
    }

    public static void main(String[] args) {
        launch(args);
    }
}

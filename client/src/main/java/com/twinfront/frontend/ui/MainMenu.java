package com.twinfront.frontend.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.layout.*;

public final class MainMenu {
    private final SceneManager scenes;
    public MainMenu(SceneManager scenes){this.scenes=scenes;}

    public Parent createView() {
        var title=MenuTheme.label("LORDS OF KINGS","front-hero-title");
        title.setMaxWidth(Double.MAX_VALUE);
        title.setAlignment(Pos.CENTER);
        var team=MenuTheme.label("ONE VISION","front-team");
        var connection=MenuTheme.label("Not connected","front-muted");

        Button create=MenuTheme.button("Create room","front-primary");
        Button join=MenuTheme.button("Join room","front-primary");
        Button settings=MenuTheme.button("Settings","front-secondary");
        Button exit=MenuTheme.button("Exit game","front-secondary");
        create.setOnAction(e->scenes.showLobbyMenu(LobbyMenu.Entry.CREATE));
        join.setOnAction(e->scenes.showLobbyMenu(LobbyMenu.Entry.JOIN));
        settings.setOnAction(e->{
            Alert alert=new Alert(Alert.AlertType.INFORMATION,"Settings will be available in the next update.");
            alert.setTitle("Settings");alert.setHeaderText(null);
            if(settings.getScene()!=null)alert.initOwner(settings.getScene().getWindow());
            alert.showAndWait();
        });
        exit.setOnAction(e->{
            Alert alert=new Alert(Alert.AlertType.CONFIRMATION,"Exit Lords Of Kings?",ButtonType.YES,ButtonType.NO);
            alert.setTitle("Exit game");alert.setHeaderText(null);
            if(exit.getScene()!=null)alert.initOwner(exit.getScene().getWindow());
            if(alert.showAndWait().orElse(ButtonType.NO)==ButtonType.YES)scenes.exitGame();
        });

        GridPane choices=new GridPane();
        choices.setHgap(12);choices.setVgap(12);
        for(int i=0;i<2;i++) {
            ColumnConstraints c=new ColumnConstraints();
            c.setPercentWidth(50);c.setHgrow(Priority.ALWAYS);choices.getColumnConstraints().add(c);
        }
        choices.add(create,0,0);choices.add(join,1,0);
        choices.add(settings,0,1);choices.add(exit,1,1);
        VBox actions=MenuTheme.panel(13,choices,connection);
        actions.setMaxWidth(480);
        actions.setAlignment(Pos.CENTER);

        VBox center=new VBox(18,team,title,actions);
        center.setAlignment(Pos.CENTER);
        center.setPadding(new Insets(24));
        center.setMaxWidth(740);
        StackPane content=new StackPane(center);
        content.setPadding(new Insets(22,24,24,24));
        // Leave the illustrated skyline visible above the menu at desktop sizes.
        StackPane.setAlignment(center,Pos.BOTTOM_CENTER);
        center.setMaxHeight(Region.USE_PREF_SIZE);
        return MenuTheme.shell(content,true);
    }
}

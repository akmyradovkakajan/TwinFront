package com.twinfront.frontend.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.layout.*;

final class ResultScreen {
    private ResultScreen(){}
    static Parent create(OutcomePresentation outcome,String faction,int slot,
                         String assetNotice,Runnable toLobby,Runnable viewBattlefield){
        var header=MenuTheme.label(outcome.kind().label,"front-result-title");
        header.getStyleClass().add("result-"+outcome.kind().name().toLowerCase(java.util.Locale.ROOT));
        var reason=MenuTheme.label(outcome.reason(),"front-body");
        reason.setAlignment(Pos.CENTER);reason.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        VBox panel=MenuTheme.panel(14);
        panel.setAlignment(Pos.CENTER);
        panel.setMaxWidth(520);
        panel.setMaxHeight(Region.USE_PREF_SIZE);
        if("OTTOMAN".equals(faction)||"BYZANTINE".equals(faction))
            panel.getChildren().add(MenuTheme.keepArt(faction.toLowerCase(java.util.Locale.ROOT),130));
        panel.getChildren().addAll(header,reason);
        if(slot>0)panel.getChildren().add(MenuTheme.label("Player "+slot+"  ·  "+("OTTOMAN".equals(faction)?"Ottoman":"BYZANTINE".equals(faction)?"Byzantine":faction),"front-muted"));
        if(!outcome.duration().isEmpty())panel.getChildren().add(MenuTheme.label("Match duration  "+outcome.duration(),"front-body"));
        var lobby=MenuTheme.button("Return to lobby","front-primary");
        var battlefield=MenuTheme.button("View battlefield","front-secondary");
        lobby.setOnAction(e->toLobby.run());battlefield.setOnAction(e->viewBattlefield.run());
        StackPane content=new StackPane(panel);
        if(outcome.statistics().available()){
            var statistics=MenuTheme.button("Match statistics","front-secondary");
            statistics.setOnAction(e->content.getChildren().setAll(StatisticsScreen.create(outcome,
                    ()->content.getChildren().setAll(panel),toLobby,viewBattlefield)));
            panel.getChildren().add(statistics);
        }else{
            panel.getChildren().add(MenuTheme.label("Match statistics unavailable from server.","front-muted"));
        }
        panel.getChildren().addAll(lobby,battlefield);
        if(assetNotice!=null&&!assetNotice.isBlank())panel.getChildren().add(MenuTheme.label(assetNotice,"front-warning"));
        content.setPadding(new Insets(20));
        return MenuTheme.shell(content,false);
    }
}

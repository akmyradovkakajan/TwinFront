package com.twinfront.frontend.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.*;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.function.ToLongFunction;

/** Responsive two-column match comparison, using the existing result menu theme. */
final class StatisticsScreen {
    private StatisticsScreen(){}
    static Node create(OutcomePresentation outcome,Runnable back,Runnable toLobby,Runnable viewBattlefield){
        var stats=outcome.statistics();
        VBox panel=MenuTheme.panel(12);
        panel.setAlignment(Pos.CENTER);panel.setMaxWidth(720);panel.setMaxHeight(Region.USE_PREF_SIZE);
        panel.getChildren().addAll(MenuTheme.label("Match statistics","front-result-title"),
                MenuTheme.label(outcome.kind().label+"  ·  "+outcome.duration(),"front-body"));
        GridPane grid=new GridPane();grid.setHgap(16);grid.setVgap(7);
        ColumnConstraints labels=new ColumnConstraints();labels.setPercentWidth(46);
        ColumnConstraints p1=new ColumnConstraints();p1.setPercentWidth(27);
        ColumnConstraints p2=new ColumnConstraints();p2.setPercentWidth(27);
        grid.getColumnConstraints().addAll(labels,p1,p2);
        var a=stats.players().get(0);var b=stats.players().get(1);
        grid.add(MenuTheme.label("Performance","front-muted"),0,0);
        grid.add(playerLabel(a),1,0);grid.add(playerLabel(b),2,0);
        int r=1;
        r=section(grid,r,"Military");
        r=row(grid,r,"Units trained",a,b,p->p.count("unitsTrained"));
        r=row(grid,r,"Enemy units defeated",b,a,p->p.count("unitsLost"));
        r=row(grid,r,"Units lost",a,b,p->p.count("unitsLost"));
        r=row(grid,r,"Units remaining",a,b,p->p.count("unitsRemaining"));
        r=row(grid,r,"Damage dealt (HP)",a,b,p->p.count("damageDealt"));
        r=row(grid,r,"Peak population",a,b,p->p.count("peakPopulation"));
        r=row(grid,r,"Final population",a,b,p->p.count("finalPopulation"));
        r=section(grid,r,"Construction");
        r=row(grid,r,"Buildings completed",a,b,p->p.count("buildingsCompleted"));
        r=row(grid,r,"Enemy structures destroyed",b,a,p->p.count("buildingsLost"));
        r=row(grid,r,"Structures lost",a,b,p->p.count("buildingsLost"));
        r=row(grid,r,"Structures remaining",a,b,p->p.count("buildingsRemaining"));
        r=section(grid,r,"Economy · collected");
        r=row(grid,r,"Total resources gathered",a,b,MatchStatisticsPresentation.Player::totalGathered);
        for(String resource:MatchStatisticsPresentation.RESOURCES)
            r=row(grid,r,title(resource),a,b,p->p.gathered().get(resource));
        r=section(grid,r,"Economy · final stock");
        for(String resource:MatchStatisticsPresentation.RESOURCES)
            r=row(grid,r,title(resource),a,b,p->p.stock().get(resource));
        grid.setPadding(new Insets(7,12,7,5));
        VBox table=new VBox(9,grid,MenuTheme.label("Training and completions exclude starting units and buildings. Structures lost/remaining include construction sites. Defeated units include commanders lost in a destroyed keep.","front-muted"));
        ScrollPane scroll=new ScrollPane(table);
        scroll.setFitToWidth(true);scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPrefViewportHeight(380);scroll.setMinHeight(120);
        scroll.setStyle("-fx-background: #192121; -fx-background-color: #192121; -fx-border-color: #64573C;");
        VBox.setVgrow(scroll,Priority.ALWAYS);
        panel.getChildren().add(scroll);
        var overview=MenuTheme.button("Result overview","front-secondary");
        var lobby=MenuTheme.button("Return to lobby","front-primary");
        var battlefield=MenuTheme.button("View battlefield","front-secondary");
        overview.setOnAction(e->back.run());lobby.setOnAction(e->toLobby.run());battlefield.setOnAction(e->viewBattlefield.run());
        HBox buttons=new HBox(8,overview,battlefield,lobby);
        for(var x:new javafx.scene.control.Button[]{overview,battlefield,lobby}){HBox.setHgrow(x,Priority.ALWAYS);x.setMinWidth(0);x.setWrapText(true);}
        panel.getChildren().add(buttons);
        return panel;
    }
    private static Label playerLabel(MatchStatisticsPresentation.Player p){
        Label label=MenuTheme.label("Player "+p.slot()+(p.own()?" (you)":"")+"\n"+title(p.faction()),"front-body");
        label.setStyle("-fx-font-weight: bold; -fx-text-fill: "+(p.own()?"#9BE9AD":"#FF8678")+";");
        return label;
    }
    private static String title(String s){return s.substring(0,1).toUpperCase(Locale.ROOT)+s.substring(1).toLowerCase(Locale.ROOT);}
    private static int section(GridPane grid,int r,String text){
        Label label=MenuTheme.label(text,"front-body");label.setStyle("-fx-font-weight: bold; -fx-text-fill: #E8C979; -fx-padding: 9 0 3 0;");
        grid.add(label,0,r,3,1);return r+1;
    }
    private static int row(GridPane grid,int r,String name,MatchStatisticsPresentation.Player a,MatchStatisticsPresentation.Player b,ToLongFunction<MatchStatisticsPresentation.Player> value){
        grid.add(MenuTheme.label(name,"front-muted"),0,r);
        var format=NumberFormat.getIntegerInstance(Locale.ROOT);
        grid.add(MenuTheme.label(format.format(value.applyAsLong(a)),"front-body"),1,r);
        grid.add(MenuTheme.label(format.format(value.applyAsLong(b)),"front-body"),2,r);
        return r+1;
    }
}

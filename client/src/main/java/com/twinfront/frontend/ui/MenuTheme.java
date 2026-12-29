package com.twinfront.frontend.ui;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

/** Shared, presentation-only shell. No gameplay image or map changes. */
final class MenuTheme {
    private static Image frontier;
    private MenuTheme() {}

    static Image image(String path) {
        var url=MenuTheme.class.getResource(path);
        return url==null ? null : new Image(url.toExternalForm(),false);
    }

    static void style(Region root) {
        var url=MenuTheme.class.getResource("/css/menu.css");
        if(url!=null && !root.getStylesheets().contains(url.toExternalForm()))
            root.getStylesheets().add(url.toExternalForm());
    }

    static Label label(String text,String style) {
        Label label=new Label(text);
        label.getStyleClass().add(style);
        label.setWrapText(true);
        return label;
    }

    static Button button(String text,String style) {
        Button button=new Button(text);
        button.getStyleClass().add(style);
        button.setMaxWidth(Double.MAX_VALUE);
        return button;
    }

    static StackPane shell(Node content,boolean animated) {
        StackPane root=new StackPane();
        root.getStyleClass().add("front-shell");
        style(root);
        Region landscape=new Region();
        if(frontier==null) frontier=image("/ui/art/frontier.png");
        if(frontier!=null && !frontier.isError()) {
            landscape.setBackground(new Background(new BackgroundImage(frontier,
                    BackgroundRepeat.NO_REPEAT,BackgroundRepeat.NO_REPEAT,
                    BackgroundPosition.CENTER,new BackgroundSize(100,100,true,true,false,true))));
        }
        landscape.setMouseTransparent(true);
        Region shade=new Region();
        shade.getStyleClass().add("front-shade");
        shade.setMouseTransparent(true);
        root.getChildren().addAll(landscape,shade,content);
        Rectangle clip=new Rectangle();
        clip.widthProperty().bind(root.widthProperty());
        clip.heightProperty().bind(root.heightProperty());
        root.setClip(clip);
        if(animated) {
            Timeline breathe=new Timeline(
                new KeyFrame(Duration.ZERO,new KeyValue(landscape.scaleXProperty(),1.0),new KeyValue(landscape.scaleYProperty(),1.0)),
                new KeyFrame(Duration.seconds(18),new KeyValue(landscape.scaleXProperty(),1.055),new KeyValue(landscape.scaleYProperty(),1.055)));
            breathe.setCycleCount(Animation.INDEFINITE);
            breathe.setAutoReverse(true);
            root.sceneProperty().addListener((obs,oldScene,newScene)->{
                if(newScene==null) breathe.stop();
                else breathe.play();
            });
        }
        return root;
    }

    static ImageView keepArt(String faction,double height) {
        ImageView view=new ImageView(image("/assets/buildings/"+faction+"/keep_0.png"));
        view.setPreserveRatio(true);
        view.setSmooth(true);
        view.setFitHeight(height);
        view.setFitWidth(height*1.13);
        view.setMouseTransparent(true);
        return view;
    }

    static Region spacer() {
        Region spacer=new Region();
        HBox.setHgrow(spacer,Priority.ALWAYS);
        return spacer;
    }

    static VBox panel(double gap,Node... children) {
        VBox panel=new VBox(gap,children);
        panel.getStyleClass().add("front-panel");
        return panel;
    }
}

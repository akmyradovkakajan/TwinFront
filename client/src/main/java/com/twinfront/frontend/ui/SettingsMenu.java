package com.twinfront.frontend.ui;

import com.twinfront.client.settings.LocalSettings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;
import java.io.IOException;
import javafx.stage.Window;
import java.util.List;

/** Main-menu settings. All seven stored fields still use the existing Student 4 repository. */
final class SettingsMenu {
    private final SceneManager scenes;
    private final TextField name=new TextField(), host=new TextField(), port=new TextField();
    private final ComboBox<String> mode=new ComboBox<>();
    private final Slider volume=new Slider(0,100,80);
    private final CheckBox sound=new CheckBox("Enable game audio");
    private final Label percent=MenuTheme.label("80%","front-heading");
    private final Label feedback=MenuTheme.label("","front-warning");
    private final Button preview=MenuTheme.button("Test sound","front-secondary");

    SettingsMenu(SceneManager scenes){this.scenes=scenes;}

    Parent createView(){
        mode.getItems().setAll("windowed","fullscreen","borderless");
        mode.setConverter(new StringConverter<>() {
            @Override public String toString(String s) {
                return switch(s==null?"":s) {
                    case "windowed" -> "Windowed";
                    case "fullscreen" -> "Full screen";
                    case "borderless" -> "Borderless";
                    default -> "";
                };
            }
            @Override public String fromString(String s){return s;}
        });
        name.setPromptText("Display name (1–20 characters)");
        host.setPromptText("127.0.0.1");
        port.setPromptText("7777");
        port.setTextFormatter(new TextFormatter<String>(c->c.getControlNewText().matches("[0-9]{0,5}")?c:null));
        mode.setMaxWidth(Double.MAX_VALUE);
        volume.setBlockIncrement(5);volume.setMajorTickUnit(25);
        volume.setShowTickMarks(true);volume.setShowTickLabels(true);
        HBox.setHgrow(volume,Priority.ALWAYS);
        volume.valueProperty().addListener((o,a,b)->updateSound());
        sound.selectedProperty().addListener((o,a,b)->updateSound());
        preview.setOnAction(e->{
            scenes.audio().preview(sound.isSelected(),level());
            feedback.setText(scenes.audio().status());
        });
        var volumeLabel=MenuTheme.label("Master volume","front-muted");
        volumeLabel.setLabelFor(volume);
        HBox slider=new HBox(10,volume,percent);slider.setAlignment(Pos.CENTER_LEFT);
        VBox audio=MenuTheme.panel(12,MenuTheme.label("Audio","front-heading"),sound,volumeLabel,slider,preview);
        VBox display=MenuTheme.panel(12,MenuTheme.label("Display","front-heading"),
                field("Window mode",mode), MenuTheme.label("Full screen: F11 returns to the desktop window. Borderless fits the current display.","front-muted"));
        VBox profile=MenuTheme.panel(12,MenuTheme.label("Local profile","front-heading"),field("Display name",name),
                MenuTheme.label("Your local identity is kept when settings change.","front-muted"));
        VBox network=MenuTheme.panel(12,MenuTheme.label("Default server","front-heading"),field("Address",host),field("Port",port));
        VBox left=new VBox(12,profile,network);
        VBox right=new VBox(12,display,audio);
        HBox columns=new HBox(12,left,right);
        for(VBox v:List.of(left,right)){v.setMinWidth(0);v.setPrefWidth(365);HBox.setHgrow(v,Priority.ALWAYS);}
        var title=MenuTheme.label("Settings","front-page-title");
        Button defaults=MenuTheme.button("Restore defaults","front-secondary"),
                cancel=MenuTheme.button("Cancel","front-secondary"),
                save=MenuTheme.button("Save & return","front-primary");
        defaults.setOnAction(e->{load(scenes.defaultSettings());feedback.setText("Defaults selected. Save to apply.");});
        cancel.setOnAction(e->scenes.showMainMenu());
        save.setOnAction(e->save());
        save.setDefaultButton(true);
        cancel.setCancelButton(true);
        feedback.setMaxWidth(Double.MAX_VALUE);
        HBox actions=new HBox(10,defaults,MenuTheme.spacer(),cancel,save);
        for(Button b:List.of(defaults,cancel,save))b.setMaxWidth(Region.USE_PREF_SIZE);
        actions.setAlignment(Pos.CENTER_LEFT);
        VBox content=new VBox(14,title,columns,feedback,actions);
        content.setMaxWidth(820);content.setPadding(new Insets(22,24,24,24));
        StackPane holder=new StackPane(content);holder.setAlignment(Pos.TOP_CENTER);
        ScrollPane scroll=new ScrollPane(holder);scroll.setFitToWidth(true);scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("front-scroll");
        load(scenes.settings());
        return MenuTheme.shell(scroll,false);
    }

    /** The network game is not paused; only audio preferences may be edited in a live match. */
    static void showMatchAudio(SceneManager scenes,Window owner){
        var value=scenes.settings();
        CheckBox enabled=new CheckBox("Enable game audio");enabled.setSelected(value.soundEnabled);
        Slider slider=new Slider(0,100,value.masterVolume);slider.setMajorTickUnit(25);
        slider.setShowTickLabels(true);slider.setShowTickMarks(true);slider.setBlockIncrement(5);
        Label percent=new Label(value.masterVolume+"%");
        Button sample=new Button("Test sound");
        Label message=new Label("The multiplayer match continues while this dialog is open.");
        message.setWrapText(true);
        Runnable update=()->{
            int level=(int)Math.round(slider.getValue());
            percent.setText(level+"%");slider.setDisable(!enabled.isSelected());
            sample.setDisable(!enabled.isSelected()||level==0);
        };
        slider.valueProperty().addListener((o,a,b)->update.run());
        enabled.selectedProperty().addListener((o,a,b)->update.run());
        sample.setOnAction(e->scenes.audio().preview(enabled.isSelected(),(int)Math.round(slider.getValue())));
        update.run();
        var dialog=new Dialog<ButtonType>();
        if(owner!=null)dialog.initOwner(owner);
        dialog.setTitle("Audio settings");
        dialog.setHeaderText("Master volume");
        HBox row=new HBox(10,slider,percent);HBox.setHgrow(slider,Priority.ALWAYS);
        row.setAlignment(Pos.CENTER_LEFT);
        dialog.getDialogPane().setContent(new VBox(12,message,enabled,row,sample));
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.APPLY,ButtonType.CANCEL);
        if(dialog.showAndWait().orElse(ButtonType.CANCEL)==ButtonType.APPLY){
            try{scenes.saveAudioSettings((int)Math.round(slider.getValue()),enabled.isSelected());}
            catch(IOException ex){new Alert(Alert.AlertType.ERROR,"Settings could not be saved. Previous preferences remain active.").showAndWait();}
        }
    }

    private static VBox field(String title,Control input){
        var label=MenuTheme.label(title,"front-muted");label.setLabelFor(input);
        input.setMaxWidth(Double.MAX_VALUE);
        return new VBox(5,label,input);
    }

    private int level(){return (int)Math.round(volume.getValue());}
    private void updateSound(){
        percent.setText(level()+"%");
        volume.setDisable(!sound.isSelected());
        preview.setDisable(!sound.isSelected()||level()==0);
    }
    private void load(LocalSettings value){
        name.setText(value.displayName);host.setText(value.serverHost);port.setText(Integer.toString(value.serverPort));
        mode.setValue(value.windowMode);volume.setValue(value.masterVolume);sound.setSelected(value.soundEnabled);
        updateSound();
    }
    private void save(){
        try {
            scenes.saveSettings(name.getText(),host.getText(),port.getText(),level(),sound.isSelected(),mode.getValue());
            scenes.showMainMenu();
        } catch(IllegalArgumentException ex){feedback.setText(ex.getMessage());}
        catch(IOException ex){feedback.setText("Settings could not be saved. Your previous preferences are unchanged.");}
    }
}

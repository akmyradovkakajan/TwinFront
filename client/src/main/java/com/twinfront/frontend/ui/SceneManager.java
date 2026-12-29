package com.twinfront.frontend.ui;

import com.twinfront.client.settings.LocalSettings;
import com.twinfront.client.settings.LocalSettingsStore;
import com.twinfront.frontend.audio.AudioCue;
import com.twinfront.frontend.audio.GameAudio;
import com.twinfront.frontend.settings.SettingsSession;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.input.KeyCombination;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import java.io.IOException;

/** Keeps one logical client session while applying presentation preferences. */
public class SceneManager {
    private Stage stage;
    private final SettingsSession settings=new SettingsSession(new LocalSettingsStore(LocalSettingsStore.defaultPath()));
    private final GameAudio audio=new GameAudio();
    private Runnable sessionCleanup = () -> {};
    private LiveGameScreen activeMatch;
    private boolean closing,exitDialogOpen;
    private String appliedMode;
    private Rectangle2D windowedBounds;

    public SceneManager(Stage stage) {
        this.stage = stage;
        configureStage(stage);
        var preferences=settings.current();
        audio.preferences(preferences.soundEnabled,preferences.masterVolume);
    }

    public LocalSettings settings(){return settings.current();}
    LocalSettings defaultSettings(){return settings.defaults();}
    public GameAudio audio(){return audio;}

    void saveSettings(String name,String host,String port,int volume,boolean enabled,String mode) throws IOException {
        LocalSettings saved=settings.save(name,host,port,volume,enabled,mode);
        audio.preferences(saved.soundEnabled,saved.masterVolume);
        // The Settings page is only opened from the main menu, with no multiplayer session in progress.
        applyWindowMode(saved.windowMode);
    }

    /** In-match audio changes keep the current stage, live connection and local player identity. */
    void saveAudioSettings(int volume,boolean enabled) throws IOException {
        var previous=settings.current();
        LocalSettings saved=settings.save(previous.displayName,previous.serverHost,
                Integer.toString(previous.serverPort),volume,enabled,previous.windowMode);
        audio.preferences(saved.soundEnabled,saved.masterVolume);
    }

    private void configureStage(Stage s){
        s.setFullScreenExitKeyCombination(KeyCombination.valueOf("F11"));
        s.setFullScreenExitHint("F11 — return to windowed display");
        s.setOnCloseRequest(event->{event.consume();requestWindowExit();});
    }

    public void showMainMenu() {
        closeSession();
        audio.menuMusic(true);
        MainMenu menu = new MainMenu(this);
        showScene(menu.createView());
    }

    public void showSettingsMenu(){
        audio.menuMusic(true);
        showScene(new SettingsMenu(this).createView());
    }

    public void showLobbyMenu() { showLobbyMenu(LobbyMenu.Entry.DEFAULT); }

    public void showLobbyMenu(LobbyMenu.Entry entry) {
        closeSession();
        audio.menuMusic(true);
        LobbyMenu lobby = new LobbyMenu(this,entry);
        showScene(lobby.createView());
    }

    public void showGameScreen() {
        closeSession();
        audio.menuMusic(false);
        GameScreen gameScreen = new GameScreen(this);
        showScene(gameScreen.createView());
    }

    public void showLiveGameScreen(LiveGameScreen screen) {
        activeMatch=screen;
        audio.menuMusic(false);
        showScene(screen.createView());
    }

    public void setSessionCleanup(Runnable cleanup) { sessionCleanup = cleanup; }
    private void closeSession() {
        activeMatch=null;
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
        if(!stage.isShowing())stage.show();
        if(appliedMode==null)applyWindowMode(settings.current().windowMode);
    }

    private Rectangle2D screenArea(){
        double x=stage.getX(),y=stage.getY(),w=stage.getWidth(),h=stage.getHeight();
        if(Double.isFinite(x)&&Double.isFinite(y)&&Double.isFinite(w)&&Double.isFinite(h)&&w>0&&h>0){
            var screens=Screen.getScreensForRectangle(x,y,w,h);
            if(!screens.isEmpty())return screens.getFirst().getVisualBounds();
        }
        return Screen.getPrimary().getVisualBounds();
    }

    private void applyWindowMode(String mode){
        if(mode.equals(appliedMode)&&(!"fullscreen".equals(mode)||stage.isFullScreen()))return;
        Rectangle2D area=screenArea();
        if((appliedMode==null||"windowed".equals(appliedMode))&&!stage.isFullScreen()&&!stage.isMaximized()
                &&Double.isFinite(stage.getX())&&Double.isFinite(stage.getY())&&stage.getWidth()>0&&stage.getHeight()>0)
            windowedBounds=new Rectangle2D(stage.getX(),stage.getY(),stage.getWidth(),stage.getHeight());
        if(stage.isFullScreen())stage.setFullScreen(false);
        boolean borderless="borderless".equals(mode);
        if((stage.getStyle()==StageStyle.UNDECORATED)!=borderless)replaceStage(borderless,area);
        stage.setMaximized(false);
        if(borderless){
            // Borderless window fits usable monitor area; no exclusive fullscreen.
            bounds(area);
        }else if("fullscreen".equals(mode)){
            stage.setFullScreen(true);
        }else{
            Rectangle2D desired=windowedBounds;
            if(desired==null)desired=new Rectangle2D(area.getMinX()+40,area.getMinY()+40,1280,720);
            double width=Math.min(area.getWidth(),Math.max(stage.getMinWidth(),desired.getWidth()));
            double height=Math.min(area.getHeight(),Math.max(stage.getMinHeight(),desired.getHeight()));
            double x=Math.max(area.getMinX(),Math.min(desired.getMinX(),area.getMaxX()-width));
            double y=Math.max(area.getMinY(),Math.min(desired.getMinY(),area.getMaxY()-height));
            bounds(new Rectangle2D(x,y,width,height));
        }
        appliedMode=mode;
    }

    private void bounds(Rectangle2D r){
        stage.setX(r.getMinX());stage.setY(r.getMinY());stage.setWidth(r.getWidth());stage.setHeight(r.getHeight());
    }

    /** Stage style cannot be changed once shown. Transfer the same scene, show replacement before closing old. */
    private void replaceStage(boolean borderless,Rectangle2D area){
        Stage previous=stage;
        Stage replacement=new Stage(borderless?StageStyle.UNDECORATED:StageStyle.DECORATED);
        replacement.setTitle(previous.getTitle());
        replacement.setMinWidth(previous.getMinWidth());
        replacement.setMinHeight(previous.getMinHeight());
        replacement.getIcons().setAll(previous.getIcons());
        configureStage(replacement);
        Scene scene=previous.getScene();
        previous.setScene(null);
        replacement.setScene(scene);
        replacement.setX(area.getMinX());replacement.setY(area.getMinY());
        stage=replacement;
        replacement.show();
        // Programmatic close is not a surrender or session shutdown.
        previous.setOnCloseRequest(null);
        previous.close();
    }

    /** Window-manager close (including Alt+F4). Never dispose a live match before its exit flow. */
    private void requestWindowExit(){
        if(closing||exitDialogOpen)return;
        if(activeMatch!=null&&activeMatch.handlesWindowClose()){
            LiveGameScreen match=activeMatch;
            match.requestWindowClose(()->{if(activeMatch==match)finishExit();});
            return;
        }
        exitDialogOpen=true;
        try{
            var alert=new Alert(Alert.AlertType.CONFIRMATION,"Exit Lords Of Kings?",ButtonType.YES,ButtonType.NO);
            alert.initOwner(stage);
            if(alert.showAndWait().orElse(ButtonType.NO)==ButtonType.YES){
                // A match may have started while the lobby confirmation was open.
                if(activeMatch!=null&&activeMatch.handlesWindowClose()){
                    LiveGameScreen match=activeMatch;
                    match.requestWindowClose(()->{if(activeMatch==match)finishExit();});
                }else finishExit();
            }
        }finally{exitDialogOpen=false;}
    }

    /** MainMenu already asks for confirmation. Retain the same safe path if called in a match. */
    public void exitGame() {
        if(activeMatch!=null&&activeMatch.handlesWindowClose())requestWindowExit();
        else finishExit();
    }
    private void finishExit(){
        if(closing)return;
        closing=true;
        try{closeSession();}
        finally{
            try{audio.close();}
            finally{stage.setOnCloseRequest(null);stage.close();}
        }
    }
}

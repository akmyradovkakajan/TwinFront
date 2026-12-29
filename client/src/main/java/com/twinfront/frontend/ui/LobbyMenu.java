package com.twinfront.frontend.ui;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.frontend.audio.AudioCue;
import com.twinfront.frontend.network.NetworkClient;
import com.twinfront.shared.protocol.Frames;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import java.util.UUID;

/** Multiplayer presentation. The existing NetworkClient and server own all room state. */
public final class LobbyMenu {
    public enum Entry { DEFAULT, CREATE, JOIN }
    private static final PseudoClass CHOSEN=PseudoClass.getPseudoClass("chosen");
    private final SceneManager scenes;
    private final Entry entry;
    private final LoadingPresentation loading=new LoadingPresentation();
    private NetworkClient network;
    private int generation;
    private JsonNode room;
    private LiveGameScreen match;
    private final TextField host=new TextField("127.0.0.1");
    private final TextField port=new TextField("7777");
    private final TextField code=new TextField();
    private final CheckBox guest=new CheckBox("Temporary local test identity (second window)");
    private final Label assetStatus=MenuTheme.label("","front-warning"),
            status=MenuTheme.label("Connect to a running server.","front-body"),
            connection=MenuTheme.label("Not connected","front-muted"),
            roomInfo=MenuTheme.label("Not in a room","front-heading"),
            playerOne=MenuTheme.label("Player 1  ·  Empty","front-player"),
            playerTwo=MenuTheme.label("Player 2  ·  Empty","front-player"),
            loadingTitle=MenuTheme.label("","front-result-title"),
            loadingDetail=MenuTheme.label("","front-body");
    private final Button connect=MenuTheme.button("Connect","front-primary"),
            create=MenuTheme.button("Create room","front-primary"),
            join=MenuTheme.button("Join room","front-secondary"),
            copy=MenuTheme.button("Copy room ID","front-secondary"),
            ottoman=MenuTheme.button("","front-faction"),
            byzantine=MenuTheme.button("","front-faction"),
            ready=MenuTheme.button("Ready","front-secondary"),
            start=MenuTheme.button("Start match","front-primary"),
            leave=MenuTheme.button("Leave room","front-secondary");
    private final ProgressIndicator progress=new ProgressIndicator();
    private StackPane loadingOverlay;
    private ScrollPane lobbyContent;

    public LobbyMenu(SceneManager scenes){this(scenes,Entry.DEFAULT);}
    public LobbyMenu(SceneManager scenes,Entry entry){this.scenes=scenes;this.entry=entry;}

    public Parent createView(){
        var preferences=scenes.settings();
        host.setText(preferences.serverHost);port.setText(Integer.toString(preferences.serverPort));
        host.setPromptText("Server address");host.setPrefColumnCount(15);host.setMaxWidth(Double.MAX_VALUE);
        port.setPromptText("Port");port.setPrefColumnCount(5);port.setMaxWidth(94);
        code.setPromptText("6-digit room code");code.setPrefColumnCount(10);code.setMaxWidth(Double.MAX_VALUE);
        code.setTextFormatter(new TextFormatter<String>(change->change.getControlNewText().matches("[0-9]{0,6}")?change:null));
        connect.setOnAction(e->{
            if(network!=null){closeConnection();status.setText("Disconnected");refresh();}
            else openConnection();
        });
        create.setOnAction(e->send("CREATE_ROOM",Frames.JSON.createObjectNode()));
        join.setOnAction(e->{
            String value=code.getText().trim();
            if(!value.matches("[1-9][0-9]{5}"))status.setText("Enter a valid six-digit room code.");
            else send("JOIN_ROOM",Frames.JSON.createObjectNode().put("roomId",value));
        });
        copy.setOnAction(e->{
            String id=network==null?null:network.roomId();
            if(id==null)return;
            ClipboardContent content=new ClipboardContent();content.putString(id);
            status.setText(Clipboard.getSystemClipboard().setContent(content)?
                    "Room ID copied: "+id:"Clipboard unavailable. Room ID: "+id);
        });
        configureFaction(ottoman,"Ottoman Empire","ottoman","OTTOMAN");
        configureFaction(byzantine,"Byzantine Empire","byzantine","BYZANTINE");
        ready.setOnAction(e->send("SET_READY",Frames.JSON.createObjectNode().put("ready",!own().path("ready").asBoolean())));
        start.setOnAction(e->send("START_GAME",Frames.JSON.createObjectNode()));
        leave.setOnAction(e->send("LEAVE_ROOM",Frames.JSON.createObjectNode()));
        Button preview=MenuTheme.button("Offline preview","front-secondary");
        Button back=MenuTheme.button("Back to main menu","front-secondary");
        preview.setOnAction(e->scenes.showGameScreen());back.setOnAction(e->scenes.showMainMenu());
        preview.setMaxWidth(Region.USE_PREF_SIZE);back.setMaxWidth(Region.USE_PREF_SIZE);

        var title=MenuTheme.label("Multiplayer","front-page-title");
        HBox header=new HBox(12,title,MenuTheme.spacer(),connection,back);
        header.setAlignment(Pos.CENTER_LEFT);

        var hostLabel=MenuTheme.label("Server address","front-muted");hostLabel.setLabelFor(host);
        var portLabel=MenuTheme.label("Port","front-muted");portLabel.setLabelFor(port);
        VBox addressBox=new VBox(4,hostLabel,host);HBox.setHgrow(addressBox,Priority.ALWAYS);
        VBox portBox=new VBox(4,portLabel,port);portBox.setPrefWidth(94);
        HBox address=new HBox(8,addressBox,portBox);
        guest.setWrapText(true);guest.setMaxWidth(Double.MAX_VALUE);
        VBox connectPanel=MenuTheme.panel(9,MenuTheme.label("Server connection","front-heading"),address,connect,guest);
        var codeLabel=MenuTheme.label("Room ID","front-muted");codeLabel.setLabelFor(code);
        VBox roomPanel=MenuTheme.panel(10,MenuTheme.label("Create or join","front-heading"),create,new Separator(),
                codeLabel,code,join);
        VBox left=new VBox(12,connectPanel,roomPanel);left.setPrefWidth(292);left.setMinWidth(240);left.setMaxWidth(330);
        if(entry==Entry.CREATE)status.setText("Connect, then create a room to invite another player.");
        else if(entry==Entry.JOIN)status.setText("Connect, then enter your friend's six-digit room ID.");

        HBox roomHeader=new HBox(10,roomInfo,MenuTheme.spacer(),copy);
        copy.setMaxWidth(Region.USE_PREF_SIZE);roomHeader.setAlignment(Pos.CENTER_LEFT);
        HBox playerRow=new HBox(10,playerOne,playerTwo);
        for(Label p:new Label[]{playerOne,playerTwo}){
            p.setMaxWidth(Double.MAX_VALUE);p.setMinWidth(0);HBox.setHgrow(p,Priority.ALWAYS);
        }
        HBox factions=new HBox(12,ottoman,byzantine);
        for(Button b:new Button[]{ottoman,byzantine}){
            b.setMinWidth(0);HBox.setHgrow(b,Priority.ALWAYS);
        }
        HBox matchActions=new HBox(10,ready,start,leave);
        for(Button b:new Button[]{ready,start,leave}){b.setMinWidth(0);HBox.setHgrow(b,Priority.ALWAYS);}
        VBox right=MenuTheme.panel(12,roomHeader,playerRow,MenuTheme.label("Choose your empire","front-heading"),factions,matchActions);
        right.setMinWidth(0);HBox.setHgrow(right,Priority.ALWAYS);
        HBox columns=new HBox(14,left,right);columns.setAlignment(Pos.TOP_LEFT);
        status.setMaxWidth(Double.MAX_VALUE);
        assetStatus.setMaxWidth(Double.MAX_VALUE);assetStatus.visibleProperty().bind(assetStatus.textProperty().isNotEmpty());
        assetStatus.managedProperty().bind(assetStatus.visibleProperty());
        VBox feedback=MenuTheme.panel(6,status,assetStatus);
        HBox foot=new HBox(12,preview);foot.setAlignment(Pos.CENTER_LEFT);
        VBox page=new VBox(14,header,columns,feedback,foot);
        page.setPadding(new Insets(20,22,22,22));page.setMaxWidth(1180);
        StackPane pageHolder=new StackPane(page);pageHolder.setAlignment(Pos.TOP_CENTER);
        ScrollPane scroll=new ScrollPane(pageHolder);lobbyContent=scroll;scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("front-scroll");
        StackPane root=MenuTheme.shell(scroll,false);

        progress.setPrefSize(48,48);progress.setMaxSize(48,48);
        loadingTitle.setAlignment(Pos.CENTER);
        loadingDetail.setAlignment(Pos.CENTER);loadingDetail.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        VBox loadingCard=MenuTheme.panel(18,MenuTheme.label("Preparing match","front-heading"),
                loadingTitle,progress,loadingDetail);
        loadingCard.setAlignment(Pos.CENTER);loadingCard.setMaxWidth(560);loadingCard.setMaxHeight(Region.USE_PREF_SIZE);
        loadingOverlay=new StackPane(loadingCard);
        loadingOverlay.getStyleClass().add("front-loading-overlay");
        loadingOverlay.setPadding(new Insets(24));loadingOverlay.setPickOnBounds(true);
        root.getChildren().add(loadingOverlay);

        scenes.setSessionCleanup(this::closeConnection);
        refresh();
        Platform.runLater(host::requestFocus);
        return root;
    }

    private void configureFaction(Button button,String label,String faction,String wire){
        var name=MenuTheme.label(label,"front-faction-name");
        VBox graphic=new VBox(6,MenuTheme.keepArt(faction,116),name);
        graphic.setAlignment(Pos.CENTER);
        graphic.setMouseTransparent(true);button.setGraphic(graphic);button.setAccessibleText(label);
        button.getStyleClass().add("faction-"+faction);
        button.setOnAction(e->send("SELECT_FACTION",Frames.JSON.createObjectNode().put("factionId",wire)));
    }

    private void openConnection(){
        int p;
        try{p=Integer.parseInt(port.getText().trim());if(p<1||p>65535)throw new NumberFormatException();}
        catch(NumberFormatException e){status.setText("Port must be 1–65535.");return;}
        String address=host.getText().trim();
        if(address.isEmpty()){status.setText("Enter a server address.");return;}
        String id=guest.isSelected()?UUID.randomUUID().toString():
                scenes.settings().playerId;
        int session=++generation;
        network=new NetworkClient(id,f->Platform.runLater(()->{if(session==generation)received(f);}),
                message->Platform.runLater(()->{if(session==generation){
                    if(match!=null)match.networkStatus(message);
                    else{
                        status.setText(message);
                        if(network!=null&&network.isClosed()){closeConnection();}
                        refresh();
                    }
                }}));
        status.setText("Connecting…");
        network.connect(address,p);refresh();
    }

    private void closeConnection(){
        generation++;
        if(network!=null)network.close();
        network=null;room=null;match=null;loading.cancelled();assetStatus.setText("");
    }

    private JsonNode own(){
        if(room!=null&&network!=null)
            for(JsonNode p:room.path("players"))
                if(network.playerId().equals(p.path("playerId").asText()))return p;
        return Frames.JSON.createObjectNode();
    }

    private void refresh(){
        boolean connected=network!=null&&network.isReady();
        String id=network==null?null:network.roomId();
        boolean inRoom=connected&&id!=null;
        boolean locked=(room!=null&&room.path("loading").asBoolean())||loading.visible();
        String faction=own().path("factionId").asText("");
        boolean selected="OTTOMAN".equals(faction)||"BYZANTINE".equals(faction);
        boolean isHost=inRoom&&room!=null&&network.playerId().equals(room.path("hostId").asText());
        boolean readyState=inRoom&&room!=null&&"READY".equals(room.path("state").asText());

        connection.setText(connected?"Connected":network==null?"Not connected":"Connecting");
        connection.pseudoClassStateChanged(CHOSEN,connected);
        connect.setText(network==null?"Connect":"Disconnect");
        host.setDisable(network!=null);port.setDisable(network!=null);guest.setDisable(network!=null);
        create.setDisable(!connected||inRoom);join.setDisable(!connected||inRoom);
        code.setDisable(!connected);code.setEditable(!inRoom);copy.setDisable(!inRoom);
        ottoman.setDisable(!inRoom||locked);byzantine.setDisable(!inRoom||locked);
        ottoman.pseudoClassStateChanged(CHOSEN,"OTTOMAN".equals(faction));
        byzantine.pseudoClassStateChanged(CHOSEN,"BYZANTINE".equals(faction));
        ready.setDisable(!inRoom||!selected||locked);
        ready.setText(own().path("ready").asBoolean()?"Cancel ready":"Ready");
        start.setDisable(!readyState||!isHost||locked);
        leave.setDisable(!inRoom||locked);

        if(!inRoom){
            roomInfo.setText("Not in a room");
            playerOne.setText("Player 1  ·  Empty");playerTwo.setText("Player 2  ·  Empty");
            playerOne.pseudoClassStateChanged(CHOSEN,false);playerTwo.pseudoClassStateChanged(CHOSEN,false);
        }else{
            if(!id.equals(code.getText()))code.setText(id);
            roomInfo.setText("Room "+id+"  ·  "+(room==null?"Waiting":room.path("state").asText("WAITING")));
            showPlayers();
        }
        refreshLoading();
    }

    private void showPlayers(){
        Label[] labels={playerOne,playerTwo};
        for(int i=0;i<2;i++){
            labels[i].setText("Player "+(i+1)+"  ·  Empty");
            labels[i].pseudoClassStateChanged(CHOSEN,false);
        }
        if(room==null)return;
        for(JsonNode p:room.path("players")){
            int slot=p.path("slot").asInt();
            if(slot<1||slot>2)continue;
            String player=p.path("playerId").asText();
            String role=player.equals(room.path("hostId").asText())?"Host":"Guest";
            String faction=switch(p.path("factionId").asText("")){
                case "OTTOMAN" -> "Ottoman";
                case "BYZANTINE" -> "Byzantine";
                default -> "Empire not selected";
            };
            boolean isReady=p.path("ready").asBoolean();
            String connected=p.path("connected").isBoolean()&&!p.path("connected").asBoolean()?" · Disconnected":"";
            Label label=labels[slot-1];
            String ownName=player.equals(network.playerId())?
                    (guest.isSelected()?"Local test guest":scenes.settings().displayName):"Player "+slot;
            label.setText(ownName+" · "+role+(player.equals(network.playerId())?" (you)":"")+"\n"
                    +faction+"\n"+(isReady?"Ready":"Not ready")+connected);
            label.pseudoClassStateChanged(CHOSEN,isReady);
        }
    }

    private void refreshLoading(){
        if(loadingOverlay==null)return;
        boolean show=loading.visible();
        loadingOverlay.setVisible(show);loadingOverlay.setManaged(show);
        lobbyContent.setDisable(show);
        loadingTitle.setText(loading.title());
        loadingDetail.setText(loading.phase()==LoadingPresentation.Phase.VERIFYING?
                "Checking local map, balance and asset versions.":assetStatus.getText());
        boolean busy=loading.phase()!=LoadingPresentation.Phase.REJECTED;
        progress.setVisible(busy);progress.setManaged(busy);
    }

    private void send(String type,ObjectNode payload){
        if(type.equals("START_GAME")||type.equals("LEAVE_ROOM")||type.equals("CREATE_ROOM")||type.equals("JOIN_ROOM"))
            assetStatus.setText("");
        if(network==null||!network.request(type,payload))status.setText("Request not sent. Check connection and room.");
        else status.setText("Waiting for server: "+type);
    }

    private void received(ObjectNode f){
        String type=f.path("type").asText();JsonNode payload=f.path("payload");
        if(type.equals("GAME_STARTED")&&match==null){
            loading.cancelled();
            match=new LiveGameScreen(scenes,network);scenes.showLiveGameScreen(match);return;
        }
        if(match!=null){match.received(f);return;}
        switch(type){
            case "ROOM_CREATED" -> {scenes.audio().play(AudioCue.CONFIRM);code.setText(f.path("roomId").asText());status.setText("Room created. Share the code.");}
            case "JOIN_RESULT","ROOM_ACTION_RESULT","ERROR" -> {
                if(!"ERROR".equals(type)&&payload.path("accepted").asBoolean(false))scenes.audio().play(AudioCue.CONFIRM);
                String message=payload.path("code").asText(type)+" "+payload.path("message").asText("");
                status.setText(message);
                if(type.equals("ERROR")&&payload.has("loadingId")){
                    loading.cancelled();
                    // Preserve the actual asset failure or show the server's cancellation reason.
                    if(assetStatus.getText().isBlank()||!assetStatus.getText().startsWith("Loading rejected:"))
                        assetStatus.setText(message);
                }
                if(network.roomId()==null){room=null;loading.cancelled();}
            }
            case "ROOM_UPDATE" -> {
                room=payload;
                loading.roomUpdate(payload.path("loading").asBoolean());
            }
            case "GAME_LOADING" -> {
                assetStatus.setText(f.path("clientLoadingStatus").asText("No local validation result."));
                loading.validation(f.path("clientLoadingAccepted").asBoolean());
            }
            default -> { /* Existing protocol events which do not change lobby controls. */ }
        }
        refresh();
    }
}

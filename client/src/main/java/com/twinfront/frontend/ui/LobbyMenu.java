package com.twinfront.frontend.ui;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.client.settings.LocalSettingsStore;
import com.twinfront.frontend.network.NetworkClient;
import com.twinfront.shared.protocol.Frames;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.UUID;

public final class LobbyMenu {
    private final SceneManager scenes;
    private NetworkClient network;
    private int generation;
    private JsonNode room;
    private LiveGameScreen match;
    private final TextField host = new TextField("127.0.0.1");
    private final TextField port = new TextField("7777");
    private final TextField code = new TextField();
    private final CheckBox guest = new CheckBox("Temporary local test identity (second window)");
    private final Label assetStatus = new Label();
    private final Label status = new Label("Connect to a running server.");
    private final Label roomInfo = new Label("Not in a room");
    private final Label players = new Label();
    private final Button connect = new Button("CONNECT"), create = new Button("CREATE ROOM"),
            join = new Button("JOIN ROOM"), ottoman = new Button("OTTOMAN"),
            byzantine = new Button("BYZANTINE"), ready = new Button("READY"),
            start = new Button("START MATCH"), leave = new Button("LEAVE ROOM");
    public LobbyMenu(SceneManager scenes) { this.scenes=scenes; }

    public Parent createView() {
        var title = new Label("MULTIPLAYER");
        title.setStyle("-fx-font-size: 36px; -fx-font-weight: bold; -fx-text-fill: #E6C78C;");
        host.setPromptText("Server address"); host.setPrefColumnCount(18);
        port.setPromptText("Port"); port.setPrefColumnCount(5);
        code.setPromptText("6-digit room code"); code.setPrefColumnCount(12);
        connect.setOnAction(e -> { if(network!=null) {closeConnection(); status.setText("Disconnected"); refresh();} else openConnection(); });
        create.setOnAction(e -> send("CREATE_ROOM",Frames.JSON.createObjectNode()));
        join.setOnAction(e -> {
            String value=code.getText().trim();
            if (!value.matches("[1-9][0-9]{5}")) status.setText("Enter a valid six-digit room code.");
            else send("JOIN_ROOM",Frames.JSON.createObjectNode().put("roomId",value));
        });
        ottoman.setOnAction(e -> send("SELECT_FACTION",Frames.JSON.createObjectNode().put("factionId","OTTOMAN")));
        byzantine.setOnAction(e -> send("SELECT_FACTION",Frames.JSON.createObjectNode().put("factionId","BYZANTINE")));
        ready.setOnAction(e -> send("SET_READY",Frames.JSON.createObjectNode().put("ready",!own().path("ready").asBoolean())));
        start.setOnAction(e -> send("START_GAME",Frames.JSON.createObjectNode()));
        leave.setOnAction(e -> send("LEAVE_ROOM",Frames.JSON.createObjectNode()));
        Button preview=new Button("OFFLINE PREVIEW"), back=new Button("BACK");
        preview.setOnAction(e->scenes.showGameScreen());
        back.setOnAction(e->scenes.showMainMenu());
        for(Label l:new Label[]{status,roomInfo,players,assetStatus}) { l.setStyle("-fx-text-fill: #E6C78C; -fx-font-size: 15px;"); l.setWrapText(true); l.setMaxWidth(720); }
        guest.setStyle("-fx-text-fill: #E6C78C;");
        VBox root=new VBox(16,title,row(host,port,connect),guest,row(create,code,join),
                roomInfo,players,row(ottoman,byzantine),row(ready,start,leave),assetStatus,status,row(preview,back));
        root.setAlignment(Pos.CENTER); root.setPadding(new Insets(24));
        root.setStyle("-fx-background-color: #171C23;");
        scenes.setSessionCleanup(this::closeConnection);
        refresh();
        return root;
    }

    private static HBox row(javafx.scene.Node... nodes) {
        HBox h=new HBox(12,nodes); h.setAlignment(Pos.CENTER); return h;
    }
    private void openConnection() {
        int p;
        try { p=Integer.parseInt(port.getText().trim()); if(p<1||p>65535) throw new NumberFormatException(); }
        catch(NumberFormatException e) {status.setText("Port must be 1–65535.");return;}
        String address=host.getText().trim();
        if(address.isEmpty()) {status.setText("Enter a server address.");return;}
        String id=guest.isSelected()?UUID.randomUUID().toString():
                new LocalSettingsStore(LocalSettingsStore.defaultPath()).load().playerId;
        int session=++generation;
        network=new NetworkClient(id,f->Platform.runLater(()->{if(session==generation) received(f);}),
                message->Platform.runLater(()->{if(session==generation) {
                    if(match!=null) match.networkStatus(message);
                    else {status.setText(message); if(network.isClosed()) {
                        closeConnection(); refresh();
                    } else refresh();}
                }}));
        status.setText("Connecting…"); refresh();
        network.connect(address,p);
    }
    private void closeConnection() {
        generation++;
        if(network!=null) network.close();
        network=null; room=null; match=null;assetStatus.setText("");
    }
    private JsonNode own() {
        if(room!=null && network!=null)
            for(JsonNode p:room.path("players")) if(network.playerId().equals(p.path("playerId").asText())) return p;
        return Frames.JSON.createObjectNode();
    }
    private void refresh() {
        boolean connected=network!=null && network.isReady();
        boolean inRoom=connected && network.roomId()!=null;
        boolean loading=room!=null && room.path("loading").asBoolean();
        boolean selected=own().path("factionId").isTextual();
        boolean isHost=inRoom && room!=null && network.playerId().equals(room.path("hostId").asText());
        boolean readyState=inRoom && room!=null && "READY".equals(room.path("state").asText());
        connect.setText(network==null?"CONNECT":"DISCONNECT");
        host.setDisable(network!=null); port.setDisable(network!=null); guest.setDisable(network!=null);
        create.setDisable(!connected||inRoom); join.setDisable(!connected||inRoom); code.setDisable(!connected); code.setEditable(!inRoom);
        ottoman.setDisable(!inRoom||loading); byzantine.setDisable(!inRoom||loading);
        ready.setDisable(!inRoom||!selected||loading); ready.setText(own().path("ready").asBoolean()?"UNREADY":"READY");
        start.setDisable(!readyState||!isHost||loading); leave.setDisable(!inRoom||loading);
        if(!inRoom) {roomInfo.setText("Not in a room");players.setText("");}
    }
    private void send(String type,ObjectNode payload) {
        if(type.equals("START_GAME")||type.equals("LEAVE_ROOM")||type.equals("CREATE_ROOM")||type.equals("JOIN_ROOM"))assetStatus.setText("");
        if(network==null || !network.request(type,payload)) status.setText("Request not sent. Check connection and room.");
        else status.setText("Waiting for server: "+type);
    }
    private void received(ObjectNode f) {
        String type=f.path("type").asText();
        JsonNode payload=f.path("payload");
        if(type.equals("GAME_STARTED")) {
            match=new LiveGameScreen(scenes,network);
            scenes.showLiveGameScreen(match); return;
        }
        if(match!=null) { match.received(f); return; }
        switch(type) {
            case "ROOM_CREATED" -> { code.setText(f.path("roomId").asText()); status.setText("Room created. Share the code."); }
            case "JOIN_RESULT","ROOM_ACTION_RESULT","ERROR" -> {
                status.setText(payload.path("code").asText(type)+" "+payload.path("message").asText(""));
                if(network.roomId()==null) room=null;
            }
            case "ROOM_UPDATE" -> {
                room=payload;
                roomInfo.setText("ROOM "+f.path("roomId").asText()+"   |   "+payload.path("state").asText()+
                        (payload.path("loading").asBoolean()?" (loading)":""));
                StringBuilder b=new StringBuilder();
                for(JsonNode p:payload.path("players")) b.append("Player ").append(p.path("slot").asInt())
                        .append(p.path("playerId").asText().equals(network.playerId())?" (you)":"")
                        .append("  |  ").append(p.path("factionId").asText("Not selected"))
                        .append("  |  ").append(p.path("ready").asBoolean()?"Ready":"Waiting").append("\n");
                players.setText(b.toString());
            }
            case "GAME_LOADING" -> {
                assetStatus.setText(f.path("clientLoadingStatus").asText("No local validation result."));
                assetStatus.setStyle("-fx-font-size: 15px; -fx-text-fill: "+
                        (f.path("clientLoadingAccepted").asBoolean()?"#E6C78C":"#FF9C84")+";");
            }
        }
        refresh();
    }
}

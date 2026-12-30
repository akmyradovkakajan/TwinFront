package com.twinfront.frontend.ui;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.frontend.input.InputController;
import com.twinfront.frontend.audio.AudioCue;
import com.twinfront.frontend.audio.BattleAudioCues;
import com.twinfront.frontend.network.NetworkClient;
import com.twinfront.frontend.network.OpponentConnection;
import com.twinfront.frontend.rendering.*;
import com.twinfront.shared.protocol.Frames;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Point2D;
import javafx.scene.Parent;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.scene.input.MouseButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.util.StringConverter;
import java.util.*;
import java.util.function.Function;

/** Client view and command dispatch. All combat/build/training outcomes are server-authoritative. */
public final class LiveGameScreen {
    private final SceneManager scenes;
    private final NetworkClient network;
    private final OpponentConnection opponent=new OpponentConnection();
    private final Canvas canvas=new Canvas();
    private final Camera camera=new Camera();
    private final LivePerformance performance=new LivePerformance();
    private final GameRenderer renderer=new GameRenderer();
    private final MinimapView minimap=new MinimapView(renderer.getMap(),camera,()->{canvas.requestFocus();render();});
    private final InteractionRules rules=new InteractionRules();
    private final InteractionHints hints=new InteractionHints(rules);
    private final ContextTooltips tooltips=new ContextTooltips();
    private final Tooltip mapTooltip=ContextTooltips.styled();
    private final Map<String,Label> stockLabels=new LinkedHashMap<>();
    private final Label populationHud=new Label(), clockHud=new Label();
    private long hoverSince,lastHoverCheck;
    private final AnimationDirector animations=new AnimationDirector();
    private final MatchEndCinematic endCinematic=new MatchEndCinematic();
    private OutcomePresentation pendingOutcome,finalOutcome;
    private final SnapshotMotion motion=new SnapshotMotion(renderer.getMap()::moveSpeed);
    private final InputController input=new InputController(canvas,camera,this::render);
    private final Label hud=new Label("Waiting for server snapshot…"), info=new Label(),
            status=new Label("Connected"), details=new Label("Select a unit or building"), queueLabel=new Label(),
            buildHint=new Label(), trainHint=new Label(),
            connectionNotice=new Label(), commanderNotice=new Label(), garrisonTitle=new Label("COMMANDER GARRISON"),
            garrisonInfo=new Label(), opponentNotice=new Label("Opponent: connection status unavailable");
    private final Button train=new Button("Train"), build=new Button("Place building"), stop=new Button("Stop [X]"),
            surrender=new Button("Surrender"), back=new Button("Back to lobby"), exitKeep=new Button("Exit keep"),
            rotatePlacement=new Button("Rotate [R]"),gateToggle=new Button("Open gate"),
            matchResult=new Button("Match result");
    private final VBox garrisonPanel=new VBox(6,garrisonTitle,garrisonInfo,exitKeep);
    private final WindowExitFlow windowExit=new WindowExitFlow();
    private Runnable confirmedClose=()->{};
    private boolean closeDialogOpen,closeScheduled;
    private String garrisonRequest;
    private final ComboBox<InteractionRules.BuildingOption> buildingOptions=new ComboBox<>();
    private final ComboBox<InteractionRules.UnitOption> unitOptions=new ComboBox<>();
    private final LinkedHashSet<String> selectedUnits=new LinkedHashSet<>();
    private String selectedBuilding,inspected;
    private LiveSnapshot snapshot;
    private StackPane screenLayer;
    private InteractionRules.BuildingOption placementType;
    private int placementRotation;
    private boolean ended,disconnected,updating,dragging,pressed,wasAnimating;
    private double pressX,pressY,mouseX=-1,mouseY=-1,dragX,dragY;
    private long lastFrame,lastGatherSend;
    private boolean renderDirty=true;
    private record Gather(String worker,String node){}
    private final ArrayDeque<Gather> gatherOrders=new ArrayDeque<>();
    private final AnimationTimer animator=new AnimationTimer(){
        @Override public void handle(long ignored){
            long now=System.nanoTime();
            refreshConnectionNotice();
            refreshMapTooltip(now);
            advanceEndCinematic(now);
            performance.pulse(now,snapshot!=null&&!ended&&!disconnected&&network.isReady(),canvas,renderer.lastStats());
            if((!disconnected||ended)&&(pendingOutcome!=null||!ended)){
                for(var cue:animations.drainSounds(now))scenes.audio().play(switch(cue){
                    case MELEE -> AudioCue.SWORD; case ARROW -> AudioCue.ARROW;
                    case CANNON -> AudioCue.CANNON; case COLLAPSE -> AudioCue.COLLAPSE;
                });
            }else animations.discardSounds();
            if(!blocked()&&!gatherOrders.isEmpty()&&now-lastGatherSend>=110_000_000L){
                Gather order=gatherOrders.removeFirst();lastGatherSend=now;
                var worker=snapshot.entity(order.worker());
                var node=snapshot.entity(order.node());
                if(own(worker)&&worker.unit()&&"worker".equals(worker.sprite().type())&&node!=null)
                    send("GATHER",Frames.JSON.createObjectNode().put("unitId",worker.id()).put("resourceNodeId",node.id()));
            }
            boolean active=motion.active(now)|animations.active(now);
            if(active||wasAnimating)refreshSelectionDetails(now);
            boolean ambient=!ended&&!disconnected&&animations.ambientActive();
            long frameInterval=(active||renderDirty)?15_000_000L:32_000_000L;
            // Coalesce network snapshots and input changes onto the single JavaFX render pulse.
            if((renderDirty||active||wasAnimating||ambient)&&now-lastFrame>=frameInterval){
                renderDirty=false;drawMap(now);lastFrame=now;wasAnimating=active;
            }
        }
    };
    public LiveGameScreen(SceneManager scenes,NetworkClient network){this.scenes=scenes;this.network=network;}

    public Parent createView(){
        renderer.preloadAnimations();
        BorderPane root=new BorderPane();root.getStyleClass().add("game-root");
        // Lock orders, camera and lobby controls during the short final presentation.
        root.addEventFilter(javafx.scene.input.InputEvent.ANY,e->{if(endCinematic.pending())e.consume();});
        var css=LiveGameScreen.class.getResource("/css/game.css");if(css!=null)root.getStylesheets().add(css.toExternalForm());
        Button base=new Button("My base"),reset=new Button("Reset camera"),menu=new Button("Menu [Esc]");
        base.setOnAction(e->{focusBase();canvas.requestFocus();render();});
        reset.setOnAction(e->{camera.reset();canvas.requestFocus();render();});
        menu.setOnAction(e->showMenu());
        stop.setOnAction(e->stopSelection());surrender.setOnAction(e->confirmSurrender());
        back.setOnAction(e->scenes.showLobbyMenu());
        matchResult.setVisible(false);matchResult.managedProperty().bind(matchResult.visibleProperty());
        matchResult.setOnAction(e->showResultOverlay());
        FlowPane actions=new FlowPane(8,6,base,reset,stop,menu,surrender,back,matchResult);
        hud.getStyleClass().add("game-hud");hud.setWrapText(true);
        // Individual HUD labels make every resource independently hoverable.
        FlowPane hudRow=new FlowPane(14,4);hudRow.setAlignment(Pos.CENTER_LEFT);
        hudRow.getChildren().add(hud);
        for(String key:InteractionHints.RESOURCES){
            Label label=new Label(InteractionRules.label(key)+" —");
            label.getStyleClass().add("game-hud");stockLabels.put(key,label);
            tooltips.install(label,()->hints.resource(key,snapshot));
            hudRow.getChildren().add(label);
        }
        populationHud.getStyleClass().add("game-hud");clockHud.getStyleClass().add("game-hud");
        hudRow.getChildren().addAll(populationHud,clockHud);
        VBox top=new VBox(8,hudRow,actions);top.getStyleClass().add("game-panel");root.setTop(top);
        StackPane viewport=new StackPane(canvas);viewport.setMinSize(0,0);
        canvas.setManaged(false);canvas.widthProperty().bind(viewport.widthProperty());canvas.heightProperty().bind(viewport.heightProperty());
        root.setCenter(viewport);
        for(Label l:List.of(info,status,details,queueLabel,buildHint,trainHint,connectionNotice,opponentNotice,commanderNotice,garrisonInfo)){l.setWrapText(true);l.setMaxWidth(Double.MAX_VALUE);}
        status.getStyleClass().add("game-status");
        connectionNotice.setStyle("-fx-text-fill: #F1B66A; -fx-font-weight: bold;");
        opponentNotice.setStyle("-fx-text-fill: #B8C5CA;");
        connectionNotice.setVisible(false);connectionNotice.setManaged(false);
        commanderNotice.setStyle("-fx-text-fill: #E6C78C;");
        commanderNotice.setVisible(false);commanderNotice.setManaged(false);
        VBox bottom=new VBox(4,info,opponentNotice,connectionNotice,commanderNotice,status,performance.label);
        if(network.developmentAssets()){
            Label assetWarning=new Label(network.assetNotice());
            assetWarning.setStyle("-fx-text-fill: #E6C78C; -fx-font-weight: bold;");
            assetWarning.setWrapText(true);bottom.getChildren().add(1,assetWarning);
        }bottom.getStyleClass().add("game-panel");root.setBottom(bottom);
        buildingOptions.setMaxWidth(Double.MAX_VALUE);unitOptions.setMaxWidth(Double.MAX_VALUE);
        buildingOptions.setConverter(converter(o->InteractionRules.label(o.type())));
        unitOptions.setConverter(converter(o->InteractionRules.label(o.type())));
        buildingOptions.valueProperty().addListener((o,a,b)->{if(!updating){cancelPlacement();refreshControls();renderDirty=true;}});
        unitOptions.valueProperty().addListener((o,a,b)->{if(!updating)refreshControls();});
        build.setMaxWidth(Double.MAX_VALUE);train.setMaxWidth(Double.MAX_VALUE);
        buildingOptions.setCellFactory(list->hintCell(o->InteractionRules.label(o.type()),this::buildingTooltip));
        unitOptions.setCellFactory(list->hintCell(o->InteractionRules.label(o.type()),this::trainingTooltip));
        // The wrappers remain hoverable even when a child control is disabled.
        // Inline hints also expose the reason without requiring a popup.
        StackPane buildingChoice=hintTarget(buildingOptions,()->buildingTooltip(buildingOptions.getValue()));
        StackPane buildingAction=hintTarget(build,()->buildingTooltip(buildingOptions.getValue()));
        StackPane trainingChoice=hintTarget(unitOptions,()->trainingTooltip(unitOptions.getValue()));
        StackPane trainingAction=hintTarget(train,()->trainingTooltip(unitOptions.getValue()));
        build.setOnAction(e->{
            if(placementType!=null){cancelPlacement();render();return;}
            if(!blocked()&&singleWorker()!=null&&buildingOptions.getValue()!=null){
                placementType=buildingOptions.getValue();placementRotation=0;gatherOrders.clear();status.setText("Choose ground for "+InteractionRules.label(placementType.type())+
                        (rotatingPlacement()?"; R rotates the structure":"")+"; Escape or right click cancels.");
                canvas.requestFocus();render();
            }
        });
        train.setOnAction(e->{
            var b=snapshot==null?null:snapshot.entity(selectedBuilding);var u=unitOptions.getValue();
            if(!blocked()&&rules.trainingBlock(snapshot,b,u).isEmpty())
                send("TRAIN",Frames.JSON.createObjectNode().put("buildingId",b.id()).put("unitType",u.type()));
        });
        Label selectedTitle=new Label("SELECTION"),buildTitle=new Label("CONSTRUCTION"),trainTitle=new Label("TRAINING");
        for(Label l:List.of(selectedTitle,buildTitle,trainTitle))l.getStyleClass().add("game-section-title");
        garrisonTitle.getStyleClass().add("game-section-title");
        exitKeep.setMaxWidth(Double.MAX_VALUE);
        exitKeep.setOnAction(e->requestExitKeep());
        garrisonPanel.setVisible(false);garrisonPanel.setManaged(false);
        rotatePlacement.setMaxWidth(Double.MAX_VALUE);
        rotatePlacement.setOnAction(e->{rotateConstruction();canvas.requestFocus();});
        gateToggle.setMaxWidth(Double.MAX_VALUE);
        gateToggle.setOnAction(e->toggleGate());
        VBox side=new VBox(8,selectedTitle,details,gateToggle,garrisonPanel,new Separator(),buildTitle,buildingChoice,buildHint,buildingAction,rotatePlacement,
                new Separator(),trainTitle,trainingChoice,trainHint,trainingAction,queueLabel);
        side.getStyleClass().add("game-panel");side.setPrefWidth(250);
        ScrollPane scroll=new ScrollPane(side);scroll.setFitToWidth(true);scroll.setPrefWidth(260);
        scroll.setMinWidth(224);scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        // Permanent minimap below the scrollable actions; never overlaps the battlefield.
        Label mapTitle=new Label("MINIMAP");mapTitle.getStyleClass().add("game-section-title");
        HBox legend=new HBox(10);
        for(String[] entry:new String[][]{{"● You","#9BE9AD"},{"● Opponent","#FF8678"},{"▪ Resources","#D5BC74"}}){
            Label item=new Label(entry[0]);item.setStyle("-fx-text-fill: "+entry[1]+"; -fx-font-size: 11px;");
            legend.getChildren().add(item);
        }
        legend.setAlignment(Pos.CENTER);
        // Canvas is not resizable. A width binding to its own VBox can feed the
        // changing child layout bounds back into the parent's preferred width on
        // every JavaFX pulse (especially with DPI/CSS rounding). Keep the square
        // bitmap and its independent holder fixed instead.
        minimap.setManaged(false);
        minimap.relocate(0,0);
        StackPane minimapHolder=new StackPane(minimap);
        double size=MinimapView.DISPLAY_SIZE;
        minimapHolder.setMinSize(size,size);
        minimapHolder.setPrefSize(size,size);
        minimapHolder.setMaxSize(size,size);
        VBox mapPanel=new VBox(5,mapTitle,minimapHolder,legend);
        mapPanel.getStyleClass().add("game-panel");mapPanel.setAlignment(Pos.CENTER);
        mapPanel.setFillWidth(false);
        scroll.setMinHeight(0);
        // Preserve the pre-minimap sidebar width; neither CSS nor child bounds
        // can expand it and push the battlefield or minimap off screen.
        VBox right=new VBox(scroll,mapPanel);VBox.setVgrow(scroll,Priority.ALWAYS);
        right.setMinWidth(260);right.setPrefWidth(260);right.setMaxWidth(260);
        root.setRight(right);
        canvas.widthProperty().addListener((o,a,b)->render());canvas.heightProperty().addListener((o,a,b)->render());
        input.install();
        // InputController still owns camera rotation/pan/zoom; selection and orders are live-specific.
        canvas.setOnMouseClicked(null);
        canvas.setOnMouseMoved(e->{mouseX=e.getX();mouseY=e.getY();hoverSince=System.nanoTime();mapTooltip.hide();if(placementType!=null)render();});
        canvas.setOnMouseExited(e->{mouseX=-1;mouseY=-1;mapTooltip.hide();if(placementType!=null)render();});
        canvas.setOnMousePressed(e->{
            mapTooltip.hide();hoverSince=0;
            canvas.requestFocus();mouseX=e.getX();mouseY=e.getY();
            if(e.getButton()==MouseButton.PRIMARY){pressed=true;dragging=false;pressX=mouseX;pressY=mouseY;dragX=mouseX;dragY=mouseY;}
        });
        canvas.setOnMouseDragged(e->{
            mapTooltip.hide();hoverSince=0;
            mouseX=e.getX();mouseY=e.getY();
            if(pressed&&placementType==null){
                dragX=mouseX;dragY=mouseY;
                if(Math.hypot(dragX-pressX,dragY-pressY)>=6)dragging=true;
            }
            renderDirty=true;
        });
        canvas.setOnMouseReleased(e->{
            mouseX=e.getX();mouseY=e.getY();
            if(snapshot==null){pressed=false;dragging=false;return;}
            var pos=gridAt(mouseX,mouseY);int x=(int)Math.floor(pos.getX()+0.5),y=(int)Math.floor(pos.getY()+0.5);
            if(e.getButton()==MouseButton.PRIMARY){
                if(placementType!=null)place(x,y);
                else if(dragging)selectBox(e.isShiftDown());
                else selectClick(hit(x,y,pos,mouseX,mouseY),e.isShiftDown());
                pressed=false;dragging=false;
            }else if(e.getButton()==MouseButton.SECONDARY){
                if(placementType!=null)cancelPlacement();
                else if(x>=0&&y>=0&&x<renderer.getMap().width()&&y<renderer.getMap().height())commandAt(x,y,hit(x,y,pos,mouseX,mouseY));
            }
            render();
        });
        canvas.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL,e->{mapTooltip.hide();hoverSince=0;});
        canvas.addEventFilter(KeyEvent.KEY_PRESSED,e->{
            mapTooltip.hide();hoverSince=0;
            if(e.getCode()==KeyCode.R&&rotatingPlacement()){rotateConstruction();e.consume();}
            else if(e.getCode()==KeyCode.F3){performance.toggle();e.consume();}
            else if(e.getCode()==KeyCode.F8){performance.toggleRun(snapshot!=null&&!ended&&!disconnected&&network.isReady(),System.nanoTime(),network.roomId());e.consume();}
            else if(e.getCode()==KeyCode.ESCAPE){
                if(placementType!=null){cancelPlacement();render();}else showMenu();
                e.consume();
            }else if(e.getCode()==KeyCode.X){stopSelection();render();e.consume();}
        });
        canvas.sceneProperty().addListener((o,oldScene,newScene)->{
            if(newScene==null){mapTooltip.hide();tooltips.hide();performance.finish("SCENE_DETACHED",System.nanoTime());animator.stop();gatherOrders.clear();animations.clear();endCinematic.clear();pendingOutcome=null;finalOutcome=null;}else animator.start();
        });
        Platform.runLater(()->{canvas.requestFocus();render();});
        screenLayer=new StackPane(root);
        render();return screenLayer;
    }
    private StackPane hintTarget(Control control,java.util.function.Supplier<String> description){
        StackPane wrapper=new StackPane(control);
        wrapper.setPickOnBounds(true);wrapper.setMinWidth(0);
        tooltips.install(wrapper,description);
        return wrapper;
    }
    private <T> ListCell<T> hintCell(Function<T,String> label,Function<T,String> description){
        return new ListCell<>(){
            final Tooltip tip=tooltips.create(()->getItem()==null?"":description.apply(getItem()));
            @Override protected void updateItem(T item,boolean empty){
                super.updateItem(item,empty);
                if(tip.isShowing())tip.hide();
                setText(empty||item==null?null:label.apply(item));
                if(empty||item==null)setTooltip(null);
                else{tip.setText(description.apply(item));setTooltip(tip);}
            }
        };
    }
    private String buildingTooltip(InteractionRules.BuildingOption option){
        return hints.building(option,snapshot,singleWorker());
    }
    private String trainingTooltip(InteractionRules.UnitOption option){
        return hints.training(option,snapshot,snapshot==null?null:snapshot.entity(selectedBuilding));
    }
    private void refreshMapTooltip(long now){
        // Only do a hit test after a deliberate hover, at most 10 times per second.
        // It never mutates selection, camera, server requests or renderer state.
        if(hoverSince==0||blocked()||placementType!=null||pressed||dragging||!canvas.isHover()||
                canvas.getScene()==null||canvas.getScene().getWindow()==null||!canvas.getScene().getWindow().isFocused()){
            if(mapTooltip.isShowing())mapTooltip.hide();
            return;
        }
        if(now-hoverSince<400_000_000L||now-lastHoverCheck<100_000_000L)return;
        lastHoverCheck=now;
        var grid=gridAt(mouseX,mouseY);
        var entity=hit((int)Math.floor(grid.getX()+.5),(int)Math.floor(grid.getY()+.5),grid,mouseX,mouseY);
        // The visible part of a tall tree is outside its one-tile ground footprint.
        // Match the renderer's resource sprite bounds for hover only.
        if(entity==null){
            double best=Double.MAX_VALUE,z=camera.getZoom();
            for(var candidate:snapshot.entities()){
                var o=candidate.sprite();
                if(!"resources".equals(o.category()))continue;
                var p=screenAt(o.x(),o.y());boolean tree="wood".equals(o.type());
                if(Math.abs(p.getX()-mouseX)>(tree?41:28)*z||mouseY<p.getY()-(tree?112:48)*z||mouseY>p.getY()+2*z)continue;
                double d=p.distance(mouseX,mouseY);
                if(d<best){entity=candidate;best=d;}
            }
        }
        String value=hints.entity(entity,snapshot);
        if(value.isEmpty()){mapTooltip.hide();return;}
        if(!value.equals(mapTooltip.getText()))mapTooltip.setText(value);
        if(!mapTooltip.isShowing()){
            var p=canvas.localToScreen(mouseX,mouseY);
            if(p!=null)mapTooltip.show(canvas,p.getX()+16,p.getY()+18);
        }
    }
    private static <T> StringConverter<T> converter(Function<T,String> f){
        return new StringConverter<>(){
            @Override public String toString(T value){return value==null?"":f.apply(value);}
            @Override public T fromString(String ignored){return null;}
        };
    }
    private boolean blocked(){return snapshot==null||ended||disconnected||!network.isReady()||windowExit.busy()||closeScheduled;}
    private boolean own(LiveSnapshot.Entity e){return e!=null&&network.playerId().equals(e.owner());}
    private Point2D gridAt(double x,double y){return camera.screenToGrid(x,y,canvas.getWidth(),canvas.getHeight());}
    private Point2D screenAt(double x,double y){
        var origin=camera.getOrigin(canvas.getWidth(),canvas.getHeight());
        return IsometricProjection.gridToScreen(x,y,camera.getDirection(),origin.getX(),origin.getY(),camera.getZoom());
    }
    private LiveSnapshot.Entity hit(int x,int y,Point2D grid,double sx,double sy){
        long now=System.nanoTime();
        // Ground and upper-body clicks both work for unit sprites.
        LiveSnapshot.Entity closest=null;double distance=Double.MAX_VALUE;
        for(var e:snapshot.entities()){
            if(!e.unit())continue;
            var p=motion.position(e,now);var projected=screenAt(p.x(),p.y());
            boolean foot=Math.abs(p.x()-grid.getX())<=0.5&&Math.abs(p.y()-grid.getY())<=0.5;
            boolean body=Math.abs(projected.getX()-sx)<=13*camera.getZoom()&&sy>=projected.getY()-38*camera.getZoom()&&sy<=projected.getY()+4*camera.getZoom();
            double d=projected.distance(sx,sy);
            if((foot||body)&&d<distance){closest=e;distance=d;}
        }
        if(closest!=null)return closest;
        for(var e:snapshot.entities())if(!e.unit()&&e.sprite().occupies(x,y))return e;
        // Also let the visible building facade be clickable, without modifying footprint coordinates.
        for(var e:snapshot.entities())if(e.building()){
            var o=e.sprite();var p=screenAt(o.x()+(o.width()-1)/2.0,o.y()+(o.height()-1)/2.0);
            double zoom=camera.getZoom();
            if(Math.abs(p.getX()-sx)<(o.width()+o.height())*12*zoom&&sy>=p.getY()-60*zoom&&sy<=p.getY())return e;
        }
        return null;
    }
    private void selectClick(LiveSnapshot.Entity target,boolean append){
        cancelPlacement();
        if(!append){selectedUnits.clear();selectedBuilding=null;inspected=null;}
        if(target==null){if(!append){selectedUnits.clear();}return;}
        if(own(target)&&target.unit()&&target.alive()){
            selectedBuilding=null;inspected=null;if(selectedUnits.size()<200)selectedUnits.add(target.id());
        }else if(own(target)&&target.building()){
            selectedUnits.clear();selectedBuilding=target.id();inspected=null;
        }else{inspected=target.id();if(!append){selectedBuilding=null;selectedUnits.clear();}}
    }
    private void selectBox(boolean append){
        if(!append)selectedUnits.clear();selectedBuilding=null;inspected=null;
        double x0=Math.min(pressX,dragX),x1=Math.max(pressX,dragX),y0=Math.min(pressY,dragY),y1=Math.max(pressY,dragY);
        long now=System.nanoTime();
        for(var e:snapshot.entities()){
            if(!own(e)||!e.unit()||!e.alive())continue;
            var p=motion.position(e,now);var v=screenAt(p.x(),p.y());
            if(v.getX()>=x0&&v.getX()<=x1&&v.getY()>=y0&&v.getY()<=y1&&selectedUnits.size()<200)selectedUnits.add(e.id());
        }
    }
    private List<String> activeUnits(){return selectedUnits.stream().filter(id->{var e=snapshot.entity(id);return own(e)&&e.unit()&&e.alive();}).toList();}
    private LiveSnapshot.Entity singleWorker(){
        if(snapshot==null||selectedUnits.size()!=1)return null;
        var e=snapshot.entity(selectedUnits.iterator().next());
        return own(e)&&e.unit()&&"worker".equals(e.sprite().type())?e:null;
    }
    private ObjectNode actorPayload(List<String> ids){
        var p=Frames.JSON.createObjectNode();
        if(ids.size()==1)p.put("unitId",ids.getFirst());
        else {var a=p.putArray("unitIds");ids.forEach(a::add);}
        return p;
    }
    private void commandAt(int x,int y,LiveSnapshot.Entity target){
        if(blocked())return;
        gatherOrders.clear();
        var ids=activeUnits();if(ids.isEmpty())return;
        if(target!=null&&"resources".equals(target.sprite().category())){
            for(String id:ids)if("worker".equals(snapshot.entity(id).sprite().type()))
                gatherOrders.addLast(new Gather(id,target.id()));
            if(gatherOrders.isEmpty())status.setText("Only workers gather resources.");
            else status.setText("Gather orders queued: "+gatherOrders.size());
            return;
        }
        if(target!=null&&own(target)&&target.building()&&!target.complete()&&singleWorker()!=null){
            send("RESUME_BUILD",Frames.JSON.createObjectNode().put("workerId",singleWorker().id()).put("buildingId",target.id()));return;
        }
        if(target!=null&&!target.owner().isBlank()&&!own(target)){
            var fighters=ids.stream().filter(id->!"worker".equals(snapshot.entity(id).sprite().type())).toList();
            if(fighters.isEmpty()){status.setText("Workers cannot attack.");return;}
            send("ATTACK",actorPayload(fighters).put("targetId",target.id()));return;
        }
        if(target!=null&&own(target)&&target.building()&&"keep".equals(target.sprite().type())&&ids.size()==1){
            var commander=snapshot.entity(ids.getFirst());
            if(GarrisonPresentation.isCommander(commander)){
                String reason=GarrisonPresentation.enterBlock(snapshot,network.playerId(),commander,target);
                if(!reason.isEmpty())status.setText(reason);
                else sendGarrison("ENTER_KEEP",commander.id(),target.id());
                return;
            }
        }
        send("MOVE_UNIT",actorPayload(ids).put("targetX",x).put("targetY",y));
    }
    private void sendGarrison(String command,String commanderId,String keepId){
        if(blocked())return;
        if(garrisonRequest!=null){status.setText("Waiting for the previous commander command.");return;}
        garrisonRequest=network.requestTracked(command,GarrisonPresentation.payload(commanderId,keepId));
        status.setText(garrisonRequest==null?"Commander command not sent.":"Sent: "+command+" — waiting for server.");
        refreshControls();
    }
    private void requestExitKeep(){
        if(blocked()||garrisonRequest!=null||snapshot==null)return;
        var keep=snapshot.entity(selectedBuilding);
        if(!GarrisonPresentation.ownKeep(keep,network.playerId())||!keep.complete())return;
        var occupant=snapshot.garrisons().get(keep.id());
        if(occupant!=null)sendGarrison("EXIT_KEEP",occupant.commanderId(),occupant.keepId());
    }
    private void showCommanderNotice(String message){
        commanderNotice.setText(message);
        commanderNotice.setVisible(!message.isEmpty());commanderNotice.setManaged(!message.isEmpty());
    }
    private void stopSelection(){
        gatherOrders.clear();
        if(blocked())return;var ids=activeUnits();if(!ids.isEmpty())send("STOP",actorPayload(ids));
    }
    private void place(int x,int y){
        if(blocked())return;
        var worker=singleWorker();
        var p=rules.placement(renderer.getMap(),snapshot,worker,placementType,x,y,placementRotation);
        if(p==null||!p.valid()){status.setText(p==null?"Choose a building":p.reason());return;}
        var payload=Frames.JSON.createObjectNode().put("unitId",worker.id())
                .put("buildingType",placementType.type()).put("x",x).put("y",y);
        if(rotatingPlacement())payload.put("rotationDegrees",placementRotation);
        send("BUILD",payload);
        cancelPlacement();
    }
    private boolean rotatingPlacement(){return placementType!=null&&FortificationVisual.rotatable(placementType.type());}
    private void rotateConstruction(){
        if(blocked()||!rotatingPlacement())return;
        placementRotation=FortificationVisual.next(placementRotation);render();
    }
    private void toggleGate(){
        var gate=snapshot==null?null:snapshot.entity(selectedBuilding);
        if(blocked()||!own(gate)||!gate.complete()||!gate.alive()||!"gate".equals(gate.sprite().type()))return;
        send("SET_GATE",Frames.JSON.createObjectNode().put("buildingId",gate.id()).put("open",!gate.sprite().gateOpen()));
        canvas.requestFocus();
    }
    private void cancelPlacement(){placementType=null;placementRotation=0;}
    boolean handlesWindowClose(){return !ended||windowExit.busy()||closeDialogOpen||closeScheduled;}
    private Alert exitAlert(String text,ButtonType... buttons){
        var alert=new Alert(Alert.AlertType.CONFIRMATION,text,buttons);
        alert.setTitle("Exit Lords Of Kings");
        if(canvas.getScene()!=null&&canvas.getScene().getWindow()!=null)alert.initOwner(canvas.getScene().getWindow());
        return alert;
    }
    void requestWindowClose(Runnable close){
        if(closeDialogOpen||windowExit.busy()||closeScheduled)return;
        confirmedClose=close;
        if(ended){scheduleClose();return;}
        if(!network.isReady()){
            handleExit(windowExit.begin(null));render();return;
        }
        closeDialogOpen=true;
        boolean confirmed;
        try{
            confirmed=exitAlert("Surrender and exit? This sends a surrender command. The server decides the final result.",
                    ButtonType.YES,ButtonType.NO).showAndWait().orElse(ButtonType.NO)==ButtonType.YES;
        }finally{closeDialogOpen=false;}
        if(!confirmed)return;
        if(ended){scheduleClose();return;}
        gatherOrders.clear();cancelPlacement();pressed=false;dragging=false;
        String id=network.requestTracked("SURRENDER",Frames.JSON.createObjectNode());
        handleExit(windowExit.begin(id));
        if(windowExit.waiting())status.setText("Surrender sent. Waiting for server before exiting…");
        render();
    }
    private void scheduleClose(){
        if(closeScheduled)return;
        closeScheduled=true;
        Platform.runLater(confirmedClose);
    }
    private void handleExit(WindowExitFlow.Decision decision){
        switch(decision){
            case CLOSE -> scheduleClose();
            case REJECTED -> {status.setText("Server rejected surrender. Window remains open.");}
            case ASK_DISCONNECT -> Platform.runLater(this::askUnconfirmedDisconnect);
            case NONE -> {}
        }
    }
    private void askUnconfirmedDisconnect(){
        if(!windowExit.uncertain()||closeScheduled||canvas.getScene()==null)return;
        closeDialogOpen=true;
        ButtonType leave=new ButtonType("Close anyway",ButtonBar.ButtonData.OK_DONE);
        ButtonType stay=new ButtonType("Keep window open",ButtonBar.ButtonData.CANCEL_CLOSE);
        try{
            String message=ended?"The server has ended the match. Close the window?":
                    "Surrender was not confirmed. Closing now disconnects you; the server decides the result. Keep the window open to reconnect or check the outcome.";
            boolean close=exitAlert(message,leave,stay).showAndWait().orElse(stay)==leave;
            handleExit(windowExit.chooseDisconnect(close));
        }finally{closeDialogOpen=false;}
        render();
    }
    private void confirmSurrender(){
        mapTooltip.hide();tooltips.hide();hoverSince=0;
        if(blocked())return;
        var alert=new Alert(Alert.AlertType.CONFIRMATION,"Surrender this match? The server will determine the result.",ButtonType.YES,ButtonType.NO);
        if(alert.showAndWait().orElse(ButtonType.NO)==ButtonType.YES&&!blocked())send("SURRENDER",Frames.JSON.createObjectNode());
    }
    private void showMenu(){
        mapTooltip.hide();tooltips.hide();hoverSince=0;
        if(endCinematic.pending())return;
        if(windowExit.busy()||closeScheduled)return;
        if(ended||(disconnected&&network.isClosed())){scenes.showLobbyMenu();return;}
        if(network.isRecovering()||!network.isReady()){
            status.setText("Reconnecting automatically. The server match is not paused.");
            return;
        }
        ButtonType resume=new ButtonType("Resume"),audioSettings=new ButtonType("Audio settings"),forfeit=new ButtonType("Surrender");
        var alert=new Alert(Alert.AlertType.INFORMATION,
                "The match is not paused.\nLeft click: select • Shift: add • Drag: group select\nRight click: move / attack / gather / resume build\nQ/E: rotate camera • R: rotate wall/gate during placement • WASD: camera • Scroll: zoom • X: stop",resume,audioSettings,forfeit);
        alert.setTitle("Game menu");alert.setHeaderText("Lords Of Kings");
        ButtonType choice=alert.showAndWait().orElse(resume);
        if(choice==forfeit)confirmSurrender();
        else if(choice==audioSettings&&!ended)SettingsMenu.showMatchAudio(scenes,canvas.getScene()==null?null:canvas.getScene().getWindow());
        canvas.requestFocus();
    }
    private void focusBase(){
        if(snapshot!=null)snapshot.entities().stream().filter(e->own(e)&&"keep".equals(e.sprite().type())).findFirst()
                .ifPresent(e->camera.focusOn(e.sprite().x()+(e.sprite().width()-1)/2.0,e.sprite().y()+(e.sprite().height()-1)/2.0));
    }
    private void send(String type,ObjectNode body){
        if(blocked()||!network.request(type,body))status.setText("Command not sent.");
        else status.setText("Sent: "+type);
    }
    public void received(ObjectNode f){
        var p=f.path("payload");
        String frameType=f.path("type").asText();
        if(garrisonRequest!=null&&garrisonRequest.equals(f.path("requestId").asText())&&
                Set.of("COMMAND_RESULT","ERROR","CLIENT_REQUEST_TIMEOUT").contains(frameType)){
            garrisonRequest=null;
            if("CLIENT_REQUEST_TIMEOUT".equals(frameType))status.setText("Commander command unconfirmed. Check server state.");
        }
        handleExit(windowExit.response(f));
        switch(f.path("type").asText()){
            case "STATE_SNAPSHOT" -> {
                boolean first=snapshot==null;
                try{
                    var next=LiveSnapshot.from(p,network.playerId());
                    boolean recovered=f.path("clientRecovered").asBoolean();
                    if(snapshot!=null&&(next.tick()<snapshot.tick()||(!recovered&&next.tick()==snapshot.tick())))return;
                    if(recovered){
                        // Drop all temporary presentation/input state; rebuild from the authoritative snapshot.
                        animations.clear();motion.clear();gatherOrders.clear();cancelPlacement();
                        selectedUnits.clear();selectedBuilding=null;inspected=null;pressed=false;dragging=false;
                        opponent.clear();updateOpponentNotice();
                        garrisonRequest=null;showCommanderNotice("");
                        disconnected=false;
                    }
                    long now=System.nanoTime();
                    animations.accept(next,now);motion.accept(next,now);snapshot=next;performance.snapshot(next,now);
                }catch(RuntimeException ex){
                    network.close();disconnected=true;garrisonRequest=null;gatherOrders.clear();status.setText("Invalid live snapshot; disconnected.");handleExit(windowExit.lost());render();return;
                }
                selectedUnits.removeIf(id->{var e=snapshot.entity(id);return !own(e)||!e.unit()||!e.alive();});
                if(snapshot.entity(selectedBuilding)==null)selectedBuilding=null;
                if(snapshot.entity(inspected)==null)inspected=null;
                if(singleWorker()==null)cancelPlacement();
                if(first)focusBase();
                if(p.path("outcome").isObject()&&p.path("outcome").path("resultReason").isTextual())showResult(p.path("outcome"));
            }
            case "ROOM_UPDATE" -> {
                if(opponent.update(p.path("players"),network.playerId()))updateOpponentNotice();
            }
            case "GAME_EVENT" -> {
                String eventType=p.path("eventType").asText();
                long now=System.nanoTime();
                if("COMBAT_HITS".equals(eventType)){
                    if(!disconnected&&!network.isRecovering())
                        animations.confirmedHits(p.path("hits"),f.path("serverTick").asLong(-1),network.playerId());
                    // This batch becomes visible only when its authoritative snapshot arrives.
                    return;
                }
                animations.event(eventType,p.path("entityId").asText(),motion,now);
                if(!ended&&!disconnected)GarrisonPresentation.notice(p,network.playerId()).ifPresent(this::showCommanderNotice);
                if(!ended&&!disconnected&&!network.isRecovering())
                    BattleAudioCues.event(eventType,p.path("playerId").asText(),network.playerId()).ifPresent(scenes.audio()::play);
            }
            case "COMMAND_RESULT","ERROR" -> {
                if(!ended){
                    if("COMMAND_RESULT".equals(f.path("type").asText())&&p.path("accepted").asBoolean(false)&&!disconnected)
                        scenes.audio().play(AudioCue.CONFIRM);
                    status.setText(GroupCommandFeedback.describe(p,f.path("type").asText()));
                }
            }
            case "GAME_OVER" -> showResult(p);
        }
        render();
    }
    private void showResult(com.fasterxml.jackson.databind.JsonNode result){
        if(ended)return;
        ended=true;cancelPlacement();gatherOrders.clear();garrisonRequest=null;
        pressed=false;dragging=false;selectedUnits.clear();selectedBuilding=null;inspected=null;
        handleExit(windowExit.authoritativeEnd());
        OutcomePresentation outcome=OutcomePresentation.from(result,network.playerId(),renderer.getMap().tickRate());
        if(outcome.kind()!=OutcomePresentation.Kind.UNAVAILABLE&&
                endCinematic.begin(result.path("resultReason").asText(),result.path("winnerPlayerId").asText(null),
                        network.playerId(),System.nanoTime())){
            pendingOutcome=outcome;
            status.setText("Match ended • Fortress destruction");
            renderDirty=true;
            refreshConnectionNotice();
            return;
        }
        presentOutcome(outcome);
    }
    private void advanceEndCinematic(long now){
        if(pendingOutcome==null)return;
        var step=endCinematic.advance(now,animations.ghosts(now));
        if(step.focus()!=null){
            var g=step.focus();var o=g.entity().sprite();
            camera.focusOn(g.x()+(o.width()-1)/2.0,g.y()+(o.height()-1)/2.0);
            if(camera.getZoom()<1.0&&canvas.getWidth()>0&&canvas.getHeight()>0)
                camera.zoomAt(1.0-camera.getZoom(),canvas.getWidth()/2,canvas.getHeight()/2,canvas.getWidth(),canvas.getHeight());
            renderDirty=true;
        }
        if(step.showResult()){
            var outcome=pendingOutcome;pendingOutcome=null;
            presentOutcome(outcome);
            render();
        }
    }
    private void presentOutcome(OutcomePresentation outcome){
        animations.discardSounds();
        scenes.audio().play(AudioCue.RESULT);
        status.setText(outcome.kind().label+" | "+outcome.reason());
        status.getStyleClass().add("game-result");
        refreshConnectionNotice();
        finalOutcome=outcome;matchResult.setVisible(true);
        showResultOverlay();
    }
    private void showResultOverlay(){
        mapTooltip.hide();tooltips.hide();hoverSince=0;
        // Reopen the same frozen result after inspecting the final battlefield, without replaying audio.
        if(finalOutcome!=null&&screenLayer!=null&&screenLayer.getChildren().size()==1&&!endCinematic.pending()){
            String faction=snapshot==null?"":snapshot.ownFaction();
            int slot=snapshot==null?0:snapshot.ownSlot();
            String warning=network.developmentAssets()?network.assetNotice():"";
            var battlefield=screenLayer.getChildren().get(0);
            Parent overlay=ResultScreen.create(finalOutcome,faction,slot,warning,
                    scenes::showLobbyMenu,()->{
                        if(screenLayer.getChildren().size()>1)
                            screenLayer.getChildren().remove(screenLayer.getChildren().size()-1);
                        battlefield.setDisable(false);
                        canvas.requestFocus();
                    });
            battlefield.setDisable(true);
            screenLayer.getChildren().add(overlay);
            // Do not leave keyboard focus on a gameplay control behind the result screen.
            overlay.setFocusTraversable(true);overlay.requestFocus();
        }
    }
    public void networkStatus(String message){
        boolean lost=!network.isReady();
        if(lost&&!disconnected&&!ended){
            cancelPlacement();gatherOrders.clear();animations.clear();motion.clear();
            pressed=false;dragging=false;
            garrisonRequest=null;showCommanderNotice("");
            opponent.clear();updateOpponentNotice();
        }
        disconnected=lost;
        if(lost)handleExit(windowExit.lost());
        if(!ended)status.setText(message);
        refreshConnectionNotice();render();
    }
    private void refreshConnectionNotice(){
        String text="";
        if(!ended){
            if(windowExit.waiting())text="Waiting for surrender acknowledgement • Keep window open";
            else if(network.state()==NetworkClient.State.RESYNCING)text="Connection restored • Synchronizing full server state";
            else if(network.isRecovering())text="Connection interrupted • Reconnecting automatically ("+
                    network.reconnectSecondsRemaining()+" s local retry budget) • Match continues on server";
            else if(network.isClosed()&&disconnected)text="Connection unavailable • Server decides the result";
        }
        if(!text.equals(connectionNotice.getText()))connectionNotice.setText(text);
        boolean visible=!text.isEmpty();
        if(connectionNotice.isVisible()!=visible){connectionNotice.setVisible(visible);connectionNotice.setManaged(visible);}
    }
    private void updateOpponentNotice(){
        opponentNotice.setText(switch(opponent.status()){
            case CONNECTED -> "Opponent: connected";
            case DISCONNECTED -> "Opponent disconnected • Match continues";
            case UNKNOWN -> "Opponent: connection status unavailable";
        });
        opponentNotice.setStyle(opponent.status()==OpponentConnection.Status.DISCONNECTED
                ?"-fx-text-fill: #F1B66A; -fx-font-weight: bold;":"-fx-text-fill: #B8C5CA;");
    }
    private Set<String> selectedForRender(){
        Set<String> ids=new HashSet<>(selectedUnits);if(selectedBuilding!=null)ids.add(selectedBuilding);return ids;
    }
    private InteractionRules.Placement preview(){
        if(placementType==null||mouseX<0||mouseY<0||snapshot==null)return null;
        var p=gridAt(mouseX,mouseY);
        return rules.placement(renderer.getMap(),snapshot,singleWorker(),placementType,(int)Math.floor(p.getX()+0.5),(int)Math.floor(p.getY()+0.5),placementRotation);
    }
    private void drawMap(long now){
        if(snapshot==null)return;
        if(canvas.getWidth()<=0||canvas.getHeight()<=0)return;
        long drawBegin=System.nanoTime();
        Set<String> selection=selectedForRender();
        renderer.render(canvas,camera,-1,-1,snapshot,motion,now,selection,preview(),animations);
        minimap.paint(snapshot,camera,canvas.getWidth(),canvas.getHeight(),selection);
        if(dragging&&placementType==null){
            var gc=canvas.getGraphicsContext2D();
            double x=Math.min(pressX,dragX),y=Math.min(pressY,dragY),w=Math.abs(dragX-pressX),h=Math.abs(dragY-pressY);
            gc.setFill(Color.web("#E8C979",0.12));gc.fillRect(x,y,w,h);gc.setStroke(Color.web("#E8C979"));gc.setLineWidth(1.5);gc.strokeRect(x,y,w,h);
        }
        long drawEnd=System.nanoTime();
        performance.frame(drawEnd,drawEnd-drawBegin,canvas,renderer.lastStats());
    }
    private static <T> void updateItems(ComboBox<T> combo,List<T> items){
        if(!combo.getItems().equals(items)){
            T old=combo.getValue();combo.getItems().setAll(items);
            if(old!=null&&items.contains(old))combo.setValue(old);else if(!items.isEmpty())combo.setValue(items.getFirst());else combo.setValue(null);
        }
    }
    private void setDetails(String value){if(!value.equals(details.getText()))details.setText(value);}
    private void refreshSelectionDetails(long now){
            var viewed=snapshot==null?null:snapshot.entity(inspected);
            if(viewed==null&&snapshot!=null)viewed=snapshot.entity(selectedBuilding);
            if(viewed==null&&snapshot!=null&&selectedUnits.size()==1)viewed=snapshot.entity(selectedUnits.iterator().next());
            if(viewed!=null){
                var o=viewed.sprite();
                setDetails(InteractionRules.label(o.type())+(o.slot()>0?" · Player "+o.slot():"")+
                        (viewed.maxHp()>0?"\nHP "+animations.displayHp(viewed,now)+"/"+viewed.maxHp():"")+
                        (viewed.unit()?"\n"+viewed.state():"")+
                        (!viewed.complete()?"\nBuild "+viewed.buildTicks()+"/"+viewed.requiredBuildTicks()+" ticks":"")+
                        (FortificationVisual.rotatable(o.type())?"\nOrientation "+o.rotationDegrees()+"°":"")+
                        ("gate".equals(o.type())&&viewed.complete()?(o.gateOpen()?"\nOPEN · both players can pass":"\nCLOSED · blocks passage"):"")+
                        (o.amount()>0?"\nRemaining "+o.amount():""));
            }else setDetails(selectedUnits.isEmpty()?"Select a unit or building":selectedUnits.size()+" owned units selected");
    }
    private void refreshControls(){
        if(updating)return;updating=true;
        try{
            var worker=singleWorker();
            var b=snapshot==null?null:snapshot.entity(selectedBuilding);
            refreshSelectionDetails(System.nanoTime());
            boolean ownGate=own(b)&&"gate".equals(b.sprite().type());
            gateToggle.setVisible(ownGate);gateToggle.setManaged(ownGate);
            gateToggle.setDisable(blocked()||!ownGate||!b.complete());
            gateToggle.setText(ownGate&&b.sprite().gateOpen()?"Close gate":"Open gate");
            boolean ownKeep=GarrisonPresentation.ownKeep(b,network.playerId());
            garrisonPanel.setVisible(ownKeep);garrisonPanel.setManaged(ownKeep);
            var occupant=ownKeep&&snapshot!=null?snapshot.garrisons().get(b.id()):null;
            if(ownKeep){
                garrisonInfo.setText(occupant!=null?InteractionRules.label(occupant.type())+" · GARRISONED\nHP "+occupant.hp()+"/"+occupant.maxHp():
                        b.complete()?"Empty · Select your commander and right-click this keep.":"Keep not completed.");
                exitKeep.setDisable(blocked()||garrisonRequest!=null||occupant==null||!b.complete());
            }else exitKeep.setDisable(true);
            List<InteractionRules.BuildingOption> choices=worker!=null&&snapshot!=null?rules.buildings(snapshot.ownFaction()):List.of();
            updateItems(buildingOptions,choices);
            var option=buildingOptions.getValue();
            var placement=preview();
            if(placementType!=null){
                buildHint.setText(hints.explain(placement==null?"Move cursor over map":placement.reason(),snapshot,placementType.cost()));
            }else if(option==null)buildHint.setText("Select one Worker");
            else{
                String whyBuild=hints.explain(rules.constructionBlock(snapshot,worker,option),snapshot,option.cost());
                buildHint.setText(InteractionRules.costText(option.cost())+" · "+option.width()+"×"+option.height()+
                        (whyBuild.isEmpty()?"":"\n"+whyBuild));
            }
            build.setText(placementType==null?"Place building":"Cancel placement");
            rotatePlacement.setVisible(rotatingPlacement());rotatePlacement.setManaged(rotatingPlacement());
            rotatePlacement.setDisable(blocked());rotatePlacement.setText("Rotate [R] · "+placementRotation+"°");
            buildingOptions.setDisable(blocked()||worker==null||placementType!=null);
            build.setDisable(blocked()||worker==null||option==null);
            var types=b==null||!own(b)?List.<InteractionRules.UnitOption>of():rules.trainable(b.sprite().type(),snapshot.ownFaction());
            updateItems(unitOptions,types);var u=unitOptions.getValue();
            String why=rules.trainingBlock(snapshot,b,u);
            String whyTrain=hints.trainingReason(snapshot,b,u);
            boolean auxiliary=own(b)&&InteractionRules.isAuxiliary(b.sprite().type());
            trainHint.setText(auxiliary?"Auxiliary building · No unit production or bonuses":
                    u==null?"Select your production building":InteractionRules.costText(u.cost())+(whyTrain.isEmpty()?"":"\n"+whyTrain));
            unitOptions.setDisable(blocked()||types.isEmpty());train.setDisable(blocked()||!why.isEmpty());
            if(b!=null&&own(b)&&!auxiliary){
                StringBuilder q=new StringBuilder("Queue: "+b.queue().size()+"/"+rules.maxTrainingQueue());
                for(var t:b.queue())q.append("\n").append(InteractionRules.label(t.type())).append(" · ").append(String.format(Locale.ROOT,"%.1fs",t.remainingTicks()/(double)renderer.getMap().tickRate()));
                queueLabel.setText(q.toString());
            }else queueLabel.setText("");
            stop.setDisable(blocked()||selectedUnits.isEmpty());surrender.setDisable(blocked());back.setDisable(endCinematic.pending()||closeScheduled||windowExit.busy()||(!ended&&!(disconnected&&network.isClosed())));
            tooltips.refresh();
        }finally{updating=false;}
    }
    private void render(){
        refreshControls();
        if(snapshot==null){
            var gc=canvas.getGraphicsContext2D();gc.setFill(Color.web("#171C23"));gc.fillRect(0,0,canvas.getWidth(),canvas.getHeight());return;
        }
        renderDirty=true;
        var r=snapshot.resources();int rate=renderer.getMap().tickRate();
        long seconds=Math.max(0,renderer.getMap().maxMatchMinutes()*60L-snapshot.tick()/rate);
        hud.setText("PLAYER "+snapshot.ownSlot()+" · "+snapshot.ownFaction()+"    |");
        for(var entry:stockLabels.entrySet()){
            String key=entry.getKey();entry.getValue().setText(InteractionRules.label(key)+" "+r.getOrDefault(key,0));
        }
        populationHud.setText("|  Population "+snapshot.activePopulation()+" + "+snapshot.reservedPopulation()+" / "+renderer.getMap().maxPopulation());
        clockHud.setText("|  "+String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60));
        info.setText("Left select · Shift add · Drag group · Right order · Q/E rotate camera · R rotate wall/gate · WASD pan · Scroll zoom · X stop · Esc menu");
    }
}


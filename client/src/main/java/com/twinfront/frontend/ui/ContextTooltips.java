package com.twinfront.frontend.ui;

import javafx.scene.Node;
import javafx.scene.control.Tooltip;
import javafx.util.Duration;
import java.util.function.Supplier;

/** One visible installed tooltip is refreshed from the latest snapshot. Cell recycling
 * does not retain old text or accumulate listeners across snapshot updates. */
final class ContextTooltips {
    private Tooltip active;
    private Supplier<String> activeText;
    static Tooltip styled(){
        Tooltip tip=new Tooltip();
        tip.setWrapText(true);
        tip.setMaxWidth(340);
        tip.setShowDelay(Duration.millis(400));
        tip.setShowDuration(Duration.seconds(30));
        tip.setHideDelay(Duration.millis(100));
        tip.setStyle("-fx-background-color: #20282a; -fx-text-fill: #f3dfad; -fx-font-size: 13px; "+
                "-fx-padding: 10; -fx-border-color: #917546; -fx-border-radius: 4; -fx-background-radius: 4;");
        return tip;
    }
    Tooltip create(Supplier<String> source){
        Tooltip tip=styled();
        // A non-empty initial value allows JavaFX to measure the popup; the real
        // contents are set before it is shown.
        tip.setText(source.get());
        tip.setOnShowing(e->{tip.setText(source.get());active=tip;activeText=source;});
        tip.setOnHidden(e->{if(active==tip){active=null;activeText=null;}});
        return tip;
    }
    void install(Node node,Supplier<String> text){Tooltip.install(node,create(text));}
    void refresh(){
        if(active!=null&&activeText!=null&&active.isShowing()){
            String next=activeText.get();
            if(!next.equals(active.getText()))active.setText(next);
        }
    }
    void hide(){if(active!=null)active.hide();active=null;activeText=null;}
}

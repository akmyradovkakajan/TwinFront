package com.twinfront.frontend.rendering;

import java.util.ArrayList;
import java.util.List;

/** Deterministic, display-only fracture of the original high-resolution directional sprite. */
final class BuildingCollapse {
    private BuildingCollapse(){}
    record Fragment(double left,double top,double width,double height,double dx,double dy,
                    double angle,double scaleY,double opacity){}
    static List<Fragment> fragments(String seed,double progress,double width,double height){
        double t=AnimationQuality.clamp(progress);
        var out=new ArrayList<Fragment>(9);
        // Roof and tower sections give way first, walls follow, foundation settles last.
        double[] rows={0,.34,.70,1};
        double[] cols={0,.34,.66,1};
        double alpha=1-AnimationQuality.smooth((t-.72)/.28);
        for(int row=2;row>=0;row--)for(int col=0;col<3;col++){
            int key=row*3+col;
            double x=cols[col],y=rows[row],w=cols[col+1]-x,h=rows[row+1]-y;
            double lag=.08+row*.105+AnimationQuality.noise(seed,80+key)*.055;
            double f=AnimationQuality.smooth((t-lag)/(.75-lag));
            double shake=Math.sin(t*95+col)*AnimationQuality.smooth(t/.07)*(1-AnimationQuality.smooth((t-.11)/.19));
            double spread=(col-1)*width*.12*f+(AnimationQuality.noise(seed,91+key)-.5)*width*.045*f;
            double drop=height*(.95-y-h/2)*f;
            double rotation=(col==1?(key%2==0?1:-1):col-1)*(9+11*AnimationQuality.noise(seed,101+key))*f;
            out.add(new Fragment(x,y,w,h,spread+shake*Math.min(2.5,width*.014),drop,
                    rotation,1-.59*f,alpha));
        }
        return out;
    }
}

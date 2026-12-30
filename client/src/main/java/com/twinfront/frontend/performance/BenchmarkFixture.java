package com.twinfront.frontend.performance;

import com.twinfront.frontend.rendering.*;
import java.util.*;

/** Deterministic client-only load fixture. Never enters the network or game engine. */
public final class BenchmarkFixture {
    private static final int[][] ROUTE={{0,0},{1,0},{2,0},{2,1},{2,2},{1,2},{0,2},{0,1}};
    private static final String[] FACING={"NORTH","EAST","EAST","SOUTH","SOUTH","WEST","WEST","NORTH"};
    private final PreviewMap map;
    private final int x,y;
    private final List<LiveSnapshot.Entity> scenery;
    public BenchmarkFixture(PreviewMap map){
        this.map=map;
        if(map.width()!=160||map.height()!=160)throw new IllegalArgumentException("160x160 required");
        boolean[][] free=new boolean[160][160];
        for(int i=0;i<160;i++)for(int j=0;j<160;j++)free[i][j]=map.isWalkable(i,j);
        List<LiveSnapshot.Entity> objects=new ArrayList<>();
        int id=0;
        for(var o:map.getObjects()){
            if(!"units".equals(o.category())){
                for(int i=o.x();i<Math.min(160,o.x()+o.width());i++)
                    for(int j=o.y();j<Math.min(160,o.y()+o.height());j++)if(i>=0&&j>=0)free[i][j]=false;
                if(o.slot()>0||o.amount()>0)objects.add(new LiveSnapshot.Entity("fixture-object-"+id++,"fixture-"+o.slot(),o,o.hp()));
            }
        }
        int bx=-1,by=-1,best=Integer.MAX_VALUE;
        for(int i=1;i<=137;i++)for(int j=1;j<=137;j++){
            int distance=(i-69)*(i-69)+(j-69)*(j-69);
            if(distance>=best)continue;
            boolean ok=true;
            for(int a=i;a<i+22&&ok;a++)for(int b=j;b<j+22;b++)if(!free[a][b]){ok=false;break;}
            if(ok){bx=i;by=j;best=distance;}
        }
        if(bx<0)throw new IllegalStateException("No clear 22x22 fixture area; cannot run honest benchmark.");
        x=bx;y=by;scenery=List.copyOf(objects);
    }
    public double centerX(){return x+10.5;}
    public double centerY(){return y+10.5;}
    public LiveSnapshot snapshot(long step){
        int phase=(int)Math.floorMod(step/10,8);
        int[] offset=ROUTE[phase];
        List<LiveSnapshot.Entity> list=new ArrayList<>(scenery);
        for(int i=0;i<400;i++){
            int slot=i/200+1,n=i%200;
            String faction=slot==1?"ottoman":"byzantine";
            String type=n==0?(slot==1?"sultan":"emperor"):switch(n%4){
                case 0->"worker";case 1->"swordsman";case 2->slot==1?"horseArcher":"archer";default->"artillery";};
            int hp= n==0?300:100;
            var o=new PreviewMap.MapObject(type,x+i%20+offset[0],y+i/20+offset[1],slot,1,1,0,"units",faction,hp);
            list.add(new LiveSnapshot.Entity("fixture-unit-"+i,"fixture-"+slot,o,hp,"MOVING",FACING[phase],0,0,true,List.of(),""));
        }
        return new LiveSnapshot(step*2,1,200,0,map.startingResources(),list,"IN_GAME","OTTOMAN");
    }
}

package com.twinfront.frontend.rendering;

import java.util.*;

/** FR-084: presentation only. All static facts come from the same verified balance
 * configuration as InteractionRules; dynamic values come from the current snapshot.
 * Never estimates the opponent's inventory or changes command validation. */
public final class InteractionHints {
    public static final List<String> RESOURCES=List.of("wood","stone","food","gold","iron");
    private static final String AUXILIARY_INFO="Auxiliary building · No unit production, trade, research, religious or population bonus";
    private final InteractionRules rules;
    public InteractionHints(InteractionRules rules){this.rules=Objects.requireNonNull(rules);}
    private static String name(String type){return InteractionRules.label(type);}

    public static String missingResources(Map<String,Integer> balance,Map<String,Integer> cost){
        List<String> missing=new ArrayList<>();
        for(String key:RESOURCES){
            int required=cost.getOrDefault(key,0),have=balance.getOrDefault(key,0);
            if(required>have)missing.add(name(key)+" "+(required-have));
        }
        return missing.isEmpty()?"":"Missing: "+String.join(" · ",missing);
    }
    public String resource(String key,LiveSnapshot snapshot){
        if(!RESOURCES.contains(key))return "";
        return name(key)+"\nYour stock: "+(snapshot==null?"Waiting for snapshot":snapshot.resources().getOrDefault(key,0));
    }
    private static String costDetails(Map<String,Integer> cost,LiveSnapshot snapshot){
        StringBuilder text=new StringBuilder("Cost: "+InteractionRules.costText(cost));
        if(snapshot!=null){
            for(String key:RESOURCES){
                int required=cost.getOrDefault(key,0);
                if(required>0)text.append("\n").append(name(key)).append(": ").append(snapshot.resources().getOrDefault(key,0))
                        .append(" in stock / ").append(required).append(" required");
            }
            String missing=missingResources(snapshot.resources(),cost);
            if(!missing.isEmpty())text.append("\n").append(missing);
        }
        return text.toString();
    }
    private String population(LiveSnapshot snapshot,int required){
        int cap=rules.config().maxPopulation;
        if(snapshot==null)return "Population cost: "+required+" · cap "+cap;
        int used=snapshot.activePopulation()+snapshot.reservedPopulation();
        String text="Population: "+snapshot.activePopulation()+" active + "+snapshot.reservedPopulation()+" reserved / "+cap+
                "\nUnit requires: "+required+" · available "+Math.max(0,cap-used);
        if(used+required>cap)text+="\nPopulation limit: need "+(used+required-cap)+" more free";
        return text;
    }
    /** Preserve the original command/preview reason, but expose exact shortages as well. */
    public String explain(String reason,LiveSnapshot snapshot,Map<String,Integer> cost){
        if(snapshot==null)return reason;
        String missing=missingResources(snapshot.resources(),cost);
        if(missing.isEmpty())return reason;
        return reason.isEmpty()?missing:reason+"\n"+missing;
    }
    public String trainingReason(LiveSnapshot snapshot,LiveSnapshot.Entity producer,InteractionRules.UnitOption option){
        String reason=rules.trainingBlock(snapshot,producer,option);
        if(option==null||snapshot==null)return reason;
        int shortfall=snapshot.activePopulation()+snapshot.reservedPopulation()+option.population()-rules.config().maxPopulation;
        if(shortfall>0){
            if("Population limit".equals(reason))reason="";
            if(!reason.isEmpty())reason+="\n";
            reason+="Population limit: need "+shortfall+" more free";
        }
        return explain(reason,snapshot,option.cost());
    }
    public String building(InteractionRules.BuildingOption option,LiveSnapshot snapshot,LiveSnapshot.Entity worker){
        if(option==null)return "Select one Worker and a building.";
        var b=rules.config().buildings.get(option.type());
        if(b==null)return name(option.type());
        String text=name(option.type())+"\nMax HP: "+b.hp+" · Build time: "+b.buildTimeSeconds+" s"+
                "\nFootprint: "+b.footprintW+" × "+b.footprintH+"\n"+costDetails(b.cost,snapshot);
        if(b.maxPerPlayer>=0){
            long count=snapshot==null?0:snapshot.entities().stream().filter(e->e.building()&&e.alive()
                    &&e.sprite().slot()==snapshot.ownSlot()&&option.type().equals(e.sprite().type())).count();
            text+="\nBuilding limit: "+(snapshot==null?"":count+" / ")+b.maxPerPlayer;
        }else text+="\nBuilding limit: unlimited";
        if(InteractionRules.isAuxiliary(option.type()))text+="\n"+AUXILIARY_INFO;
        String why=rules.constructionBlock(snapshot,worker,option);
        return why.isEmpty()?text:text+"\n"+why;
    }
    public String training(InteractionRules.UnitOption option,LiveSnapshot snapshot,LiveSnapshot.Entity producer){
        if(option==null)return "Select your production building and a unit.";
        var u=rules.config().units.get(option.type());
        if(u==null)return name(option.type());
        String text=name(option.type())+"\nMax HP: "+u.hp+" · Training time: "+u.trainingTimeSeconds+" s"+
                "\n"+costDetails(u.cost,snapshot)+"\n"+population(snapshot,u.populationCost);
        if(producer!=null)text+="\nQueue: "+producer.queue().size()+" / "+rules.maxTrainingQueue();
        String why=rules.trainingBlock(snapshot,producer,option);
        return why.isEmpty()?text:text+"\n"+why;
    }
    public String entity(LiveSnapshot.Entity entity,LiveSnapshot snapshot){
        if(entity==null)return "";
        var o=entity.sprite();
        if("resources".equals(o.category())){
            if(!RESOURCES.contains(o.type()))return "";
            return name(o.type())+" resource node\nRemaining: "+o.amount()+"\nYour stock: "+
                    (snapshot==null?"Waiting for snapshot":snapshot.resources().getOrDefault(o.type(),0));
        }
        String text=name(o.type())+" · Player "+o.slot()+"\nHP: "+o.hp()+" / "+entity.maxHp();
        if(entity.unit()){
            var u=rules.config().units.get(o.type());
            if(u!=null){
                text+="\n"+(u.trainable?"Cost: "+InteractionRules.costText(u.cost)+"\nTraining time: "+u.trainingTimeSeconds+" s":"Initial commander · not trainable");
                text+="\nPopulation cost: "+u.populationCost;
            }
        }else if(entity.building()){
            var b=rules.config().buildings.get(o.type());
            if(b!=null)text+="\nCost: "+InteractionRules.costText(b.cost)+"\nBuild time: "+b.buildTimeSeconds+" s";
            if(InteractionRules.isAuxiliary(o.type()))text+="\n"+AUXILIARY_INFO;
            if(!entity.complete())text+="\nUnder construction";
            if("gate".equals(o.type())&&entity.complete())text+="\nGate: "+(o.gateOpen()?"Open":"Closed");
        }
        return text;
    }
}

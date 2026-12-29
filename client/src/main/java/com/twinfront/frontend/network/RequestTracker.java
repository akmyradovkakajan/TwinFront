package com.twinfront.frontend.network;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import java.util.function.Predicate;

/** Retains the exact envelope until its matching response or bounded timeout.
 * The retry and acknowledgement operations are serialized, so acknowledging
 * a request prevents later retry scheduling. The server owns idempotency. */
final class RequestTracker {
    static final long TIMEOUT_NS=5_000_000_000L;
    static final int MAX_RETRIES=2;
    static final int MAX_PENDING=128;
    private record Pending(ObjectNode envelope,long sentAt,int retries) {}
    record Notice(String type, boolean exhausted, int attempt, boolean queued,String requestId) {}
    private final Map<String,Pending> pending=new HashMap<>();

    synchronized boolean send(ObjectNode envelope,long now,Predicate<ObjectNode> enqueue){
        String id=envelope.path("requestId").asText();
        if(id.isBlank()||pending.size()>=MAX_PENDING||pending.containsKey(id))return false;
        ObjectNode copy=envelope.deepCopy();
        // Hold the lock until queued and registered; a fast response cannot race registration.
        if(!enqueue.test(copy.deepCopy()))return false;
        pending.put(id,new Pending(copy,now,0));
        return true;
    }
    synchronized boolean acknowledge(String id){return pending.remove(id)!=null;}
    synchronized List<Notice> retryDue(long now,Predicate<ObjectNode> enqueue){
        List<Notice> notices=new ArrayList<>();
        var it=pending.entrySet().iterator();
        while(it.hasNext()){
            var entry=it.next();
            var p=entry.getValue();
            if(now-p.sentAt()<TIMEOUT_NS)continue;
            String type=p.envelope().path("type").asText();
            if(p.retries()>=MAX_RETRIES){
                it.remove();
                notices.add(new Notice(type,true,p.retries(),false,entry.getKey()));
            }else{
                boolean queued=enqueue.test(p.envelope().deepCopy());
                int attempt=p.retries()+1;
                entry.setValue(new Pending(p.envelope(),now,attempt));
                notices.add(new Notice(type,false,attempt,queued,entry.getKey()));
            }
        }
        return notices;
    }
    synchronized void clear(){pending.clear();}
}

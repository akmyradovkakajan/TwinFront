package com.twinfront.server;

import com.twinfront.server.game.Student3PeakTransportScenario;
import com.twinfront.server.lifecycle.RoomRetention;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import java.net.*;
import java.util.concurrent.TimeUnit;

/** CONTROLLED integration fixture only: absent from the production/shaded JAR.
 * Real RoomService, TCP, snapshots and tick scheduler; test-only preparation.
 * Explicit opt-in, loopback only, fixed separate port. Never deploy. */
public final class Stage16PeakServer {
    public static final int PORT=7788;
    static RoomService rooms(String assets)throws Exception {
        if(assets==null||!assets.matches("LOK-ASSET-[0-9a-f]{64}"))
            throw new IllegalArgumentException("Expected verified asset manifest version");
        var meta=OfficialMatchMetadata.loadDefault();
        return new RoomService(meta,assets,TimeUnit.SECONDS.toNanos(30),
                RoomRetention.DEFAULT_RETENTION_NANOS,(id,first,second)->{
            var start=System.nanoTime();
            var engine=Student3PeakTransportScenario.create(id,first,second);
            var snapshot=engine.snapshot();
            if(snapshot.units().size()!=400||snapshot.outcome()!=null||snapshot.tick()>22000)
                throw new IllegalStateException("Invalid controlled peak scenario");
            System.out.printf("STAGE16 CONTROLLED fixture prepared: room=%s tick=%d units=%d setupMs=%d%n",
                    id,snapshot.tick(),snapshot.units().size(),(System.nanoTime()-start)/1_000_000);
            return engine;
        });
    }
    public static void main(String[] args)throws Exception{
        if(!"1".equals(System.getenv("LOK_STAGE16_TEST_SERVER")))
            throw new IllegalStateException("Test-only server requires explicit Stage16 opt-in");
        var service=rooms(System.getenv("SERVER_ASSET_MANIFEST_VERSION"));
        try(var listener=new ServerSocket()){
            listener.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),PORT));
            System.out.println("STAGE16 CONTROLLED TCP FIXTURE — NOT A RELEASE MATCH");
            System.out.println("127.0.0.1:"+PORT+" | In-memory extra food and 1-second worker preparation | 400 ground units");
            while(true){
                var socket=listener.accept();
                Thread.ofVirtual().start(()->ServerMain.serve(socket,service));
            }
        }
    }
}

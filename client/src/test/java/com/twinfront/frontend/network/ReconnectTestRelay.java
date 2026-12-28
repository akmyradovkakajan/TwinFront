package com.twinfront.frontend.network;

import java.io.*;
import java.net.*;
import java.util.*;

/** Local-only TCP relay for controlled manual and automated reconnect tests. */
public final class ReconnectTestRelay implements AutoCloseable{
        final ServerSocket listener;
        final int upstream;
        private boolean allowed=true,closed;
        private final Set<Socket> sockets=new HashSet<>();
        ReconnectTestRelay(int upstream)throws IOException{
            this.upstream=upstream;
            listener=new ServerSocket(0,20,InetAddress.getByName("127.0.0.1"));
            Thread.ofVirtual().start(this::accept);
        }
        int port(){return listener.getLocalPort();}
        private void accept(){
            while(true)try{
                Socket client=listener.accept();
                synchronized(this){
                    if(closed||!allowed){client.close();continue;}
                    Socket server=new Socket();
                    try{server.connect(new InetSocketAddress("127.0.0.1",upstream),1000);}
                    catch(IOException e){client.close();server.close();continue;}
                    sockets.add(client);sockets.add(server);
                    Thread.ofVirtual().start(()->copy(client,server));
                    Thread.ofVirtual().start(()->copy(server,client));
                }
            }catch(IOException e){return;}
        }
        private void copy(Socket from,Socket to){
            try{from.getInputStream().transferTo(to.getOutputStream());}
            catch(IOException ignored){}
            finally{synchronized(this){closeSocket(from);closeSocket(to);sockets.remove(from);sockets.remove(to);}}
        }
        private static void closeSocket(Socket s){try{s.close();}catch(IOException ignored){}}
        synchronized void cut(){allowed=false;sockets.forEach(ReconnectTestRelay::closeSocket);sockets.clear();}
        synchronized void restore(){allowed=true;}
        public synchronized void close(){closed=true;cut();try{listener.close();}catch(IOException ignored){}}
        /** Manual GUI test helper; loopback only, no token inspection or logging. */
    public static void main(String[] args)throws IOException{
        int upstream=args.length==0?7777:Integer.parseInt(args[0]);
        try(var relay=new ReconnectTestRelay(upstream);var console=new Scanner(System.in)){
            System.out.println("Relay 127.0.0.1:"+relay.port()+" -> 127.0.0.1:"+upstream);
            System.out.println("Connect player A through this relay and player B directly to the server.");
            System.out.println("Commands: cut | restore | quit");
            while(console.hasNextLine()){
                switch(console.nextLine().trim().toLowerCase(Locale.ROOT)){
                    case "cut" -> {relay.cut();System.out.println("Relay disconnected; attempts blocked.");}
                    case "restore" -> {relay.restore();System.out.println("Relay restored; client may reconnect.");}
                    case "quit" -> {return;}
                    default -> System.out.println("Commands: cut | restore | quit");
                }
            }
        }
    }
}

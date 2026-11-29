package com.mylife.movies;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import org.json.JSONObject;
import java.net.Socket;
import java.net.InetSocketAddress;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

final class PcBridge {
    private static final AtomicBoolean busy=new AtomicBoolean(false);
    static boolean validIp(String ip){
        if(!ip.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))return false;
        String[] p=ip.split("\\.");int[] n=new int[4];for(int i=0;i<4;i++){n[i]=Integer.parseInt(p[i]);if(n[i]>255)return false;}
        return n[0]==10 || (n[0]==192&&n[1]==168) || (n[0]==172&&n[1]>=16&&n[1]<=31);
    }
    static void send(Context context,SharedPreferences p,boolean pending){
        if(!p.getBoolean("pcMode",false)||!busy.compareAndSet(false,true))return;
        SharedPreferences pc=context.getSharedPreferences("pc",Context.MODE_PRIVATE);
        String ip=pc.getString("ip",""), token=pc.getString("token",""), session=p.getString("pcSession","");
        long position=pending?p.getLong("pendingPosition",-1):p.getLong("position",-1);
        String state=pending?"Posible final":p.getString("playback","No disponible");
        new Thread(()->{
            try{
                if(!validIp(ip)||!token.matches("[a-f0-9]{24}")||session.isEmpty()||!p.getBoolean("pcMode",false)||!session.equals(p.getString("pcSession","")))return;
                if(pending?SystemClock.elapsedRealtime()>p.getLong("pcPendingUntil",0):(!p.getBoolean("running",false)||SystemClock.elapsedRealtime()>p.getLong("deadline",0)))return;
                JSONObject j=new JSONObject().put("token",token).put("session",session).put("position",position).put("state",state).put("pending",pending);
                try(Socket socket=new Socket()){
                    socket.connect(new InetSocketAddress(ip,8765),1500);socket.setSoTimeout(1500);
                    socket.getOutputStream().write((j.toString()+"\n").getBytes(StandardCharsets.UTF_8));socket.getOutputStream().flush();
                    String reply=new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.UTF_8)).readLine();
                    if(pending&&"OK".equals(reply)&&session.equals(p.getString("pcSession","")))p.edit().putBoolean("pcDelivered",true).apply();
                }
            }catch(Exception ignored){}finally{busy.set(false);}
        },"PC-bridge").start();
    }
}

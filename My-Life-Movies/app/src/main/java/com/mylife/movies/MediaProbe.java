package com.mylife.movies;

import android.content.ComponentName;
import android.content.SharedPreferences;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import java.util.List;

public class MediaProbe extends NotificationListenerService {
    static volatile boolean connected;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (!connected) return;
            sample();
            handler.postDelayed(this, 2500);
        }
    };
    @Override public void onListenerConnected() {
        connected = true;
        handler.removeCallbacks(poll);
        handler.post(poll);
    }
    @Override public void onListenerDisconnected() { connected = false; handler.removeCallbacks(poll); getSharedPreferences("probe", MODE_PRIVATE).edit().remove("autoTitle").remove("autoDuration").putBoolean("running",false).apply(); }
    @Override public void onDestroy() { connected = false; handler.removeCallbacks(poll); getSharedPreferences("probe", MODE_PRIVATE).edit().remove("autoTitle").remove("autoDuration").putBoolean("running",false).apply(); super.onDestroy(); }
    private void sample() {
        SharedPreferences p = getSharedPreferences("probe", MODE_PRIVATE);
        if (!p.getBoolean("running", false)) {
            if(p.getBoolean("pcMode",false)&&p.getBoolean("pendingMovie",false)&&!p.getBoolean("pcDelivered",false)
                && SystemClock.elapsedRealtime()<p.getLong("pcPendingUntil",0)) PcBridge.send(this,p,true);
            return;
        }
        if (SystemClock.elapsedRealtime() > p.getLong("deadline", 0)) {
            p.edit().putBoolean("running",false).remove("autoTitle").remove("autoDuration").putString("status","Prueba finalizada.").apply(); return;
        }
        try {
            MediaSessionManager m = getSystemService(MediaSessionManager.class);
            List<MediaController> sessions = m.getActiveSessions(new ComponentName(this, MediaProbe.class));
            SharedPreferences.Editor e = p.edit();
            e.putInt("samples", p.getInt("samples", 0) + 1);
            for (MediaController c : sessions) {
                if (!c.getPackageName().equals("com.netflix.ninja") && !c.getPackageName().equals("com.netflix.mediaclient")) continue;
                e.putBoolean("seen",true).putString("status","Sesión de Netflix detectada");
                MediaMetadata md = c.getMetadata();
                if (md != null) {
                    String title = md.getString(MediaMetadata.METADATA_KEY_TITLE);
                    if (title == null || title.trim().isEmpty()) title = md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
                    if (title != null && !title.trim().isEmpty()) e.putString("title",title);
                    long duration = md.getLong(MediaMetadata.METADATA_KEY_DURATION);
                    if (duration > 0) e.putLong("duration",duration);
                }
                PlaybackState state = c.getPlaybackState();
                if (state != null) {
                    e.putString("playback", stateName(state.getState()));
                    long position = state.getPosition();
                    if (position >= 0) e.putLong("position",position);
                }
                e.apply();
                if (p.getBoolean("movieTracking",false)) observeMovie(p,md,state);
                if(p.getBoolean("pcMode",false)) PcBridge.send(this,p,p.getBoolean("pendingMovie",false));
                return;
            }
            e.putString("status","No hay sesión visible de Netflix en esta muestra").apply();
            if (p.getBoolean("movieTracking",false)) observeMovie(p,null,null);
            if(p.getBoolean("pcMode",false)&&p.getBoolean("pendingMovie",false)) PcBridge.send(this,p,true);
        } catch (RuntimeException ex) {
            p.edit().putString("status","No se pudo consultar la sesión: " + ex.getClass().getSimpleName()).apply();
        }
    }
    private void observeMovie(SharedPreferences p,MediaMetadata md,PlaybackState state) {
        long position=state==null?-1:state.getPosition();
        int code=state==null?PlaybackState.STATE_NONE:state.getState();
        long previous=p.getLong("moviePosition",-1);
        long high=p.getLong("movieHigh",-1);
        boolean wasPlaying=p.getBoolean("movieWasPlaying",false);
        long now=SystemClock.elapsedRealtime();
        long quiet=p.getLong("movieQuietSince",0);
        long started=p.getLong("movieStarted",0);
        boolean playedEnough=wasPlaying && high>=300000L && started>0 && now-started>=60000L;
        boolean knownEnd=playedEnough && md!=null && position>=0 && md.getLong(MediaMetadata.METADATA_KEY_DURATION)>0
            && position>=md.getLong(MediaMetadata.METADATA_KEY_DURATION)*0.98;
        boolean reset=playedEnough && previous>=300000L && position>=0 && position<=30000L;
        boolean stopped=code==PlaybackState.STATE_STOPPED || code==PlaybackState.STATE_NONE;
        if (knownEnd || reset || (playedEnough && stopped && quiet>0 && now-quiet>=10000L)) {
            SharedPreferences.Editor e=p.edit().putBoolean("pendingMovie",true).putLong("pendingPosition",Math.max(high,position))
                .putBoolean("running",false).remove("movieTracking").putString("status","Posible final detectado. Abre la app para confirmar.");
            String title=p.getString("movieTitle","");
            if(!title.isEmpty()) e.putString("pendingTitle",title);
            e.putLong("pcPendingUntil",now+60000L).apply();return;
        }
        SharedPreferences.Editor e=p.edit();
        if(stopped && playedEnough){if(quiet==0)e.putLong("movieQuietSince",now);}
        else e.remove("movieQuietSince");
        if(position>=0)e.putLong("moviePosition",position);
        if(code==PlaybackState.STATE_PLAYING && position>=0){
            e.putBoolean("movieWasPlaying",true).putLong("movieHigh",Math.max(high,position));
            if(started==0)e.putLong("movieStarted",now);
            if(md!=null){String t=md.getString(MediaMetadata.METADATA_KEY_TITLE);if(t!=null&&!t.trim().isEmpty())e.putString("movieTitle",t);}
        }
        e.apply();
    }
    private String stateName(int state) {
        switch (state) {
            case PlaybackState.STATE_PLAYING: return "Reproduciendo";
            case PlaybackState.STATE_PAUSED: return "Pausa";
            case PlaybackState.STATE_STOPPED: return "Detenido";
            case PlaybackState.STATE_BUFFERING: return "Cargando";
            case PlaybackState.STATE_NONE: return "Sin estado";
            default: return "Código " + state;
        }
    }
}

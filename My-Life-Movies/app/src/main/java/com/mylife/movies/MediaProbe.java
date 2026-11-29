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
        if (!p.getBoolean("running", false)) return;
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
                String authorized = p.getString("autoTitle","");
                if (!authorized.isEmpty() && md != null && state != null) {
                    String current = md.getString(MediaMetadata.METADATA_KEY_TITLE);
                    if (current == null || current.trim().isEmpty()) current = md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
                    long duration = md.getLong(MediaMetadata.METADATA_KEY_DURATION);
                    long position = state.getPosition();
                    if (authorized.equals(current) && duration > 0 && duration == p.getLong("autoDuration",-1) && position >= 0 && position >= duration * 0.98 && position <= duration + 1000L) {
                        p.edit().remove("autoTitle").remove("autoDuration").putBoolean("running",false).remove("autoTitle").remove("autoDuration").putString("status","Final aproximado detectado; envío solicitado").apply();
                        DiscordSender.send(this,"Netflix — final aproximado detectado: "+current);
                    }
                }
                return;
            }
            e.putString("status","No hay sesión visible de Netflix en esta muestra").apply();
        } catch (RuntimeException ex) {
            p.edit().putString("status","No se pudo consultar la sesión: " + ex.getClass().getSimpleName()).apply();
        }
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

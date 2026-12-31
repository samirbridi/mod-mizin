package com.modmizin;

import android.content.ComponentName;
import android.content.Context;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import android.view.KeyEvent;

import java.util.List;

/**
 * O Android só mostra a música em reprodução a quem tem acesso às notificações. Este serviço existe
 * apenas para isso: ele não lê nem guarda notificações.
 */
public class Midia extends NotificationListenerService {
    private static MediaController atual;
    private static MediaController.Callback cb;
    private static MediaSessionManager.OnActiveSessionsChangedListener troca;
    static Runnable ouvinte;
    /** Última vez que a música começou, parou ou trocou. */
    static long mudou;
    private static String estado = "";

    @Override public void onListenerConnected() { liga(this); Arranque.assume(this); }

    static void liga(Context x) {
        Context c = x.getApplicationContext();
        MediaSessionManager m = (MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
        ComponentName eu = new ComponentName(c, Midia.class);
        try {
            if (troca == null) {
                MediaSessionManager.OnActiveSessionsChangedListener l = Midia::escolhe;
                m.addOnActiveSessionsChangedListener(l, eu);
                troca = l;
            }
            escolhe(m.getActiveSessions(eu));
        } catch (SecurityException e) {
            escolhe(null);
        }
    }

    private static void escolhe(List<MediaController> l) {
        MediaController n = null;
        if (l != null) for (MediaController k : l) {
            if (k.getMetadata() == null || k.getMetadata().getDescription().getTitle() == null) continue;
            if (n == null || (!toca(n) && toca(k))) n = k;
        }
        if (atual != null && cb != null) atual.unregisterCallback(cb);
        atual = n;
        if (n != null) {
            cb = new MediaController.Callback() {
                @Override public void onPlaybackStateChanged(PlaybackState s) { avisa(); }
                @Override public void onMetadataChanged(MediaMetadata d) { avisa(); }
            };
            n.registerCallback(cb);
        }
        avisa();
    }

    private static void avisa() {
        MediaMetadata d = atual == null ? null : atual.getMetadata();
        String e = tocando() + "|" + (d == null ? "" : d.getDescription().getTitle());
        if (!e.equals(estado)) { estado = e; mudou = SystemClock.uptimeMillis(); }
        if (ouvinte != null) ouvinte.run();
    }
    private static boolean toca(MediaController k) { return k.getPlaybackState() != null && k.getPlaybackState().getState() == PlaybackState.STATE_PLAYING; }

    static MediaController sessao() { return atual; }
    static boolean tocando() { return atual != null && toca(atual); }

    static void tecla(Context c, int code) {
        if (atual != null) {
            MediaController.TransportControls t = atual.getTransportControls();
            if (code == KeyEvent.KEYCODE_MEDIA_NEXT) t.skipToNext();
            else if (code == KeyEvent.KEYCODE_MEDIA_PREVIOUS) t.skipToPrevious();
            else if (tocando()) t.pause();
            else t.play();
            return;
        }
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        long n = SystemClock.uptimeMillis();
        am.dispatchMediaKeyEvent(new KeyEvent(n, n, KeyEvent.ACTION_DOWN, code, 0));
        am.dispatchMediaKeyEvent(new KeyEvent(n, n, KeyEvent.ACTION_UP, code, 0));
    }
}

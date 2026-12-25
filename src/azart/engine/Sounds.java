package azart.engine;

import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.SoundPool;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Sounds and music on a phone. If something can not be heard, the game goes on in silence. */
public final class Sounds {
    private static final int VOICES = 16, THEMES = 5;
    private static final Map<String, Integer> SOUNDS = new ConcurrentHashMap<>();
    /** Songs that this phone can not play. */
    private static final Set<String> BAD = new HashSet<>();
    private static final AudioAttributes GAME = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    private static SoundPool pool;
    private static MediaPlayer music;
    /** What the music player does: nothing, reads, plays. */
    private static volatile int state;
    private static boolean asleep;
    private static String room = "", playing = "", last = "", trying = "";
    private static int theme = -1, wait;
    private static float level;
    /** Songs of the player for billiards. */
    public static File songs;
    /** From 0 to 1. */
    public static float volume = 0.8f, musicVolume = 0.5f;

    public static synchronized void start() {
        if (pool != null) return;
        pool = new SoundPool.Builder().setMaxStreams(VOICES).setAudioAttributes(GAME).build();
        Thread t = new Thread(() -> read("sounds"), "sounds");
        t.setDaemon(true);
        t.start();
    }

    private static void read(String folder) {
        try {
            String[] l = Files.assets.list(folder);
            if (l != null) for (String n : l) {
                String path = folder + "/" + n;
                if (path.equals("sounds/music")) continue;
                if (!n.endsWith(".ogg")) read(path);
                else try (AssetFileDescriptor f = Files.assets.openFd(path)) {
                    SOUNDS.put(path.substring(7, path.length() - 4), pool.load(f, 1));
                }
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("no sound: " + e);
        }
    }

    public static void play(SoundEvent e, float volume, float pitch) {
        Integer id = SOUNDS.get(e.path());
        if (id == null || Sounds.volume <= 0 || asleep) return;
        float v = Math.max(0, Math.min(1, volume)) * Sounds.volume;
        pool.play(id, v, v, 1, 0, Math.max(0.5f, Math.min(2, pitch)));
    }

    /** Another room has another music. The old one fades away. */
    public static synchronized void room(String name) { room = name; }

    /** The game is hidden behind another application, or is seen again. */
    public static synchronized void sleep(boolean yes) {
        asleep = yes;
        try {
            if (music != null && state == 2) {
                if (yes) music.pause();
                else music.start();
            }
        } catch (IllegalStateException e) {
            drop();
        }
        if (pool == null) return;
        if (yes) pool.autoPause();
        else pool.autoResume();
    }

    private static void drop() {
        if (music != null) music.release();
        music = null;
        state = 0;
    }

    /** The songs have been changed: those that play now stop. */
    public static synchronized void renew() {
        BAD.clear();
        if (playing.equals("billard") || room.equals("billard")) drop();
    }

    /** One song after another. */
    public static synchronized void tick() {
        if (asleep) return;
        if (state == 2) {
            try {
                level = playing.equals(room) ? Math.min(1, level + 0.01f) : level - 0.04f;
                if (level <= 0) drop();
                else music.setVolume(level * musicVolume * 0.7f, level * musicVolume * 0.7f);
            } catch (IllegalStateException e) {
                drop();
            }
        }
        if (state != 0 || musicVolume <= 0 || --wait > 0) return;
        wait = 10;
        choose();
    }

    private static void choose() {
        MediaPlayer m = new MediaPlayer();
        music = m;
        playing = room;
        state = 1;
        level = 0.02f;
        trying = "";
        try {
            m.setAudioAttributes(GAME);
            List<File> l = new ArrayList<>();
            File[] own = room.equals("billard") && songs != null ? songs.listFiles() : null;
            if (own != null) for (File f : own) if (f.isFile() && !BAD.contains(f.getName())) l.add(f);
            if (!l.isEmpty()) {
                Collections.shuffle(l);
                File f = l.get(0).getName().equals(last) && l.size() > 1 ? l.get(1) : l.get(0);
                trying = last = f.getName();
                m.setDataSource(f.getPath());
            } else {
                int n = (int) (Math.random() * (theme < 0 ? THEMES : THEMES - 1));
                if (theme >= 0 && n >= theme) n++;
                theme = n;
                AssetManager a = Files.assets;
                try (AssetFileDescriptor f = a.openFd("sounds/music/casino" + (n + 1) + ".ogg")) {
                    m.setDataSource(f.getFileDescriptor(), f.getStartOffset(), f.getLength());
                }
            }
            String song = trying;
            m.setOnPreparedListener(p -> ready(p));
            m.setOnCompletionListener(p -> done(p));
            m.setOnErrorListener((p, what, extra) -> {
                bad(p, song);
                return true;
            });
            m.prepareAsync();
        } catch (IOException | RuntimeException e) {
            System.err.println("no music: " + e);
            bad(m, trying);
        }
    }

    private static synchronized void ready(MediaPlayer p) {
        if (p != music) return;
        try {
            p.setVolume(0, 0);
            p.start();
            state = 2;
            if (asleep) p.pause();
        } catch (IllegalStateException e) {
            drop();
        }
    }

    private static synchronized void done(MediaPlayer p) { if (p == music) drop(); }

    private static synchronized void bad(MediaPlayer p, String song) {
        if (!song.isEmpty()) BAD.add(song);
        if (p != music) return;
        drop();
        wait = 40;
    }

    private Sounds() {}
}

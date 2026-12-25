package azart;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import azart.client.MenuScreen;
import azart.engine.Files;
import azart.engine.Game;
import azart.engine.Gl;
import azart.engine.Lang;
import azart.engine.Sounds;
import azart.play.Account;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;

import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.egl.EGLDisplay;
import javax.microedition.khronos.opengles.GL10;

/** The game as an application of a phone. Everything of the game happens in the thread that draws. */
public final class Main extends Activity implements GLSurfaceView.Renderer {
    private static final int SONGS = 7;
    private static boolean started;
    private GLSurfaceView view;
    private volatile boolean broken;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Sys.main = this;
        Stage.touch = true;
        Files.assets = getApplicationContext().getAssets();
        Sounds.songs = new File(getFilesDir(), "billard");
        System.setProperty("azart.save", new File(getFilesDir(), "save.txt").getPath());
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) cutout();
        view = new GLSurfaceView(this);
        view.setEGLContextClientVersion(2);
        view.setEGLConfigChooser(new Chooser());
        view.setPreserveEGLContextOnPause(true);
        view.setRenderer(this);
        view.setOnTouchListener((v, e) -> {
            touch(e);
            return true;
        });
        setContentView(view);
        wide();
    }

    /** The game may lie under the camera of the screen: there is only an empty edge there. */
    @android.annotation.TargetApi(28)
    private void cutout() {
        WindowManager.LayoutParams p = getWindow().getAttributes();
        try {
            // 1 is LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            WindowManager.LayoutParams.class.getField("layoutInDisplayCutoutMode").setInt(p, 1);
            getWindow().setAttributes(p);
        } catch (ReflectiveOperationException e) {
            // Then there is a black edge.
        }
    }

    /** No bars of the phone around the game. */
    private void wide() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) wide();
    }

    /** Only the first finger plays. */
    private void touch(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> later(() -> Stage.fingerDown(x, y));
            case MotionEvent.ACTION_MOVE -> later(() -> Stage.fingerMove(x, y));
            case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> later(Stage::fingerUp);
            default -> {}
        }
    }

    /** In the thread of the game. */
    private void later(Runnable r) {
        view.queueEvent(() -> {
            if (!started || broken) return;
            try {
                r.run();
            } catch (Throwable t) {
                fail(t);
            }
        });
    }

    @Override
    public void onBackPressed() {
        later(() -> {
            if (Game.screen instanceof MenuScreen && MenuScreen.first()) quit();
            else Stage.back();
        });
    }

    void quit() {
        runOnUiThread(() -> {
            finishAndRemoveTask();
        });
    }

    @Override
    protected void onPause() {
        Sounds.sleep(true);
        if (started && !broken) later(Account::save);
        super.onPause();
        view.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        view.onResume();
        Sounds.sleep(false);
        wide();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (!isFinishing()) return;
        // The thread of the game stands already: whoever leaves a round has given up.
        if (started && !broken) try {
            Stage.leave();
        } catch (RuntimeException e) {
            // The application is closed anyway.
        }
        System.exit(0);
    }

    // ---- the thread of the game ----

    @Override
    public void onSurfaceCreated(GL10 g, EGLConfig c) {
        if (broken) return;
        try {
            Gl.start();
        } catch (Throwable t) {
            fail(t);
        }
    }

    @Override
    public void onSurfaceChanged(GL10 g, int w, int h) {
        if (broken) return;
        try {
            if (started) Game.resize(w, h);
            else {
                Stage.load();
                Sounds.start();
                Stage.start(w, h);
                started = true;
            }
        } catch (Throwable t) {
            fail(t);
        }
    }

    @Override
    public void onDrawFrame(GL10 g) {
        if (broken || !started) return;
        try {
            Stage.clock();
            Stage.frame();
        } catch (Throwable t) {
            fail(t);
        }
    }

    /** Shows what has happened, so that a picture of it can be sent. */
    private void fail(Throwable t) {
        broken = true;
        StringWriter s = new StringWriter();
        t.printStackTrace(new PrintWriter(s));
        System.err.println(s);
        String text = Build.MODEL + ", Android " + Build.VERSION.RELEASE + "\n" + s.toString().substring(0, Math.min(1500, s.toString().length()));
        runOnUiThread(() -> new AlertDialog.Builder(this).setTitle("Ошибка: пришли снимок этого экрана").setMessage(text).setCancelable(false).setPositiveButton("Закрыть", (d, n) -> finishAndRemoveTask()).show());
    }

    // ---- songs for billiards ----

    void pick() {
        runOnUiThread(() -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("audio/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            try {
                startActivityForResult(i, SONGS);
            } catch (RuntimeException e) {
                Toast.makeText(this, "Нет приложения для выбора файлов", Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override
    protected void onActivityResult(int what, int how, Intent data) {
        super.onActivityResult(what, how, data);
        if (what != SONGS || how != RESULT_OK || data == null) return;
        List<Uri> l = new ArrayList<>();
        ClipData c = data.getClipData();
        if (c != null) for (int i = 0; i < c.getItemCount(); i++) l.add(c.getItemAt(i).getUri());
        else if (data.getData() != null) l.add(data.getData());
        if (l.isEmpty()) return;
        new Thread(() -> copy(l), "songs").start();
    }

    /** The songs are copied into the game: the files of the phone may be moved later. */
    private void copy(List<Uri> l) {
        File to = Sounds.songs, fresh = new File(getFilesDir(), "billard_new");
        clean(fresh);
        int n = 0;
        if (fresh.mkdirs()) for (Uri u : l) {
            File f = new File(fresh, "song" + n);
            try (InputStream in = getContentResolver().openInputStream(u); OutputStream out = new FileOutputStream(f)) {
                byte[] b = new byte[1 << 16];
                for (int k; (k = in.read(b)) > 0; ) out.write(b, 0, k);
                n++;
            } catch (IOException | RuntimeException e) {
                f.delete();
            }
        }
        int all = n;
        if (all > 0) {
            clean(to);
            if (!fresh.renameTo(to)) all = 0;
            Sounds.renew();
        }
        int done = all;
        later(Sys::recount);
        boolean ru = Lang.code.equals("ru");
        runOnUiThread(() -> Toast.makeText(this, done > 0 ? (ru ? "Песен добавлено: " : "Songs added: ") + done : ru ? "Не получилось добавить песни" : "The songs were not added", Toast.LENGTH_LONG).show());
    }

    private static void clean(File folder) {
        File[] l = folder.listFiles();
        if (l != null) for (File f : l) f.delete();
        folder.delete();
    }

    /** Smooth edges if the phone can, and a deep enough buffer for what lies above what. */
    private static final class Chooser implements GLSurfaceView.EGLConfigChooser {
        @Override
        public EGLConfig chooseConfig(EGL10 egl, EGLDisplay d) {
            for (int[] want : new int[][]{{24, 4}, {24, 0}, {16, 4}, {16, 0}}) {
                int[] a = {EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, want[0], 0x3040, 4, EGL10.EGL_SAMPLE_BUFFERS, want[1] > 0 ? 1 : 0, EGL10.EGL_SAMPLES, want[1], EGL10.EGL_NONE};
                EGLConfig[] c = new EGLConfig[1];
                int[] n = new int[1];
                if (egl.eglChooseConfig(d, a, c, 1, n) && n[0] > 0) return c[0];
            }
            throw new IllegalStateException("no OpenGL ES 2");
        }
    }
}

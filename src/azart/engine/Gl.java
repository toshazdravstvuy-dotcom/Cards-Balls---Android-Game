package azart.engine;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.opengl.Matrix;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

import static android.opengl.GLES20.*;

/** The picture on a phone. There are no ready quads there: each is two triangles, and the light is counted by a small program. */
public final class Gl {
    private static final String VERTEX = """
            uniform mat4 eye;
            attribute vec3 place;
            attribute vec2 point;
            attribute vec4 color;
            varying vec2 at;
            varying vec4 light;
            void main() {
                at = point;
                light = color;
                gl_Position = eye * vec4(place, 1.0);
            }
            """, PIXEL = """
            precision mediump float;
            uniform sampler2D picture;
            varying highp vec2 at;
            varying vec4 light;
            void main() {
                vec4 c = texture2D(picture, at) * light;
                if (c.a < 0.004) discard;
                gl_FragColor = c;
            }
            """;
    /** Two triangles for each quad of the largest heap. */
    private static final int QUADS = 8192;
    private static final ShortBuffer ORDER = ByteBuffer.allocateDirect(QUADS * 12).order(ByteOrder.nativeOrder()).asShortBuffer();
    private static final float[] EYE = new float[16];
    private static int program, eye;

    static {
        for (int i = 0; i < QUADS; i++) for (int j : new int[]{0, 1, 2, 0, 2, 3}) ORDER.put((short) (i * 4 + j));
        ((Buffer) ORDER).position(0);
    }

    /** The screen is new, or the phone has thrown everything away. */
    public static void start() {
        program = glCreateProgram();
        glAttachShader(program, shader(GL_VERTEX_SHADER, VERTEX));
        glAttachShader(program, shader(GL_FRAGMENT_SHADER, PIXEL));
        glBindAttribLocation(program, 0, "place");
        glBindAttribLocation(program, 1, "point");
        glBindAttribLocation(program, 2, "color");
        glLinkProgram(program);
        int[] ok = new int[1];
        glGetProgramiv(program, GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) throw new IllegalStateException("program: " + glGetProgramInfoLog(program));
        eye = glGetUniformLocation(program, "eye");
        glUseProgram(program);
        glUniform1i(glGetUniformLocation(program, "picture"), 0);
        Batch.forget();
    }

    private static int shader(int kind, String text) {
        int s = glCreateShader(kind);
        glShaderSource(s, text);
        glCompileShader(s);
        int[] ok = new int[1];
        glGetShaderiv(s, GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) throw new IllegalStateException("shader: " + glGetShaderInfoLog(s));
        return s;
    }

    public static void viewport(int w, int h) { glViewport(0, 0, w, h); }

    public static void begin() {
        glUseProgram(program);
        glActiveTexture(GL_TEXTURE0);
        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        glEnable(GL_DEPTH_TEST);
        glDepthFunc(GL_LEQUAL);
        glDisable(GL_CULL_FACE);
        for (int i = 0; i < 3; i++) glEnableVertexAttribArray(i);
    }

    public static void clear(float r, float g, float b) {
        glDisable(GL_SCISSOR_TEST);
        glClearColor(r, g, b, 1);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
    }

    public static void clearDepth() { glClear(GL_DEPTH_BUFFER_BIT); }

    public static void flat(int w, int h) {
        Matrix.orthoM(EYE, 0, 0, w, h, 0, -1000, 1000);
        glUniformMatrix4fv(eye, 1, false, EYE, 0);
    }

    public static void deep(double right, double top, double near, double far, double x, double y, double z) {
        Matrix.frustumM(EYE, 0, (float) -right, (float) right, (float) -top, (float) top, (float) near, (float) far);
        Matrix.translateM(EYE, 0, (float) x, (float) y, (float) z);
        glUniformMatrix4fv(eye, 1, false, EYE, 0);
    }

    public static void scissor(int x, int y, int w, int h) {
        glEnable(GL_SCISSOR_TEST);
        glScissor(x, y, w, h);
    }

    public static void noScissor() { glDisable(GL_SCISSOR_TEST); }

    public static int texture(String path, boolean smooth, boolean repeat) {
        // The largest sheet of cards is too large for a phone, half of it is enough.
        if (path.equals("gui/cards.png")) path = "gui/cards_half.png";
        byte[] b = Files.read(path);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        // Colors come already multiplied by their alpha.
        Bitmap p = BitmapFactory.decodeByteArray(b, 0, b.length, o);
        if (p == null) throw new IllegalStateException("picture " + path);
        int[] id = new int[1];
        glGenTextures(1, id, 0);
        glBindTexture(GL_TEXTURE_2D, id[0]);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, smooth ? GL_LINEAR_MIPMAP_LINEAR : GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, smooth ? GL_LINEAR : GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, repeat ? GL_REPEAT : GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, repeat ? GL_REPEAT : GL_CLAMP_TO_EDGE);
        GLUtils.texImage2D(GL_TEXTURE_2D, 0, p, 0);
        if (smooth) GLES20.glGenerateMipmap(GL_TEXTURE_2D);
        p.recycle();
        return id[0];
    }

    public static void bind(int id) { glBindTexture(GL_TEXTURE_2D, id); }

    public static void quads(FloatBuffer place, ByteBuffer color, int corners) {
        ((Buffer) place).position(0);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 20, place);
        ((Buffer) place).position(3);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, 20, place);
        ((Buffer) color).position(0);
        glVertexAttribPointer(2, 4, GL_UNSIGNED_BYTE, true, 0, color);
        glDrawElements(GL_TRIANGLES, corners / 4 * 6, GL_UNSIGNED_SHORT, ORDER);
    }

    private Gl() {}
}

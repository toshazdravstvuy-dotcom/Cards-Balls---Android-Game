package azart.engine;

import android.content.res.AssetManager;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** On a phone pictures, sounds and texts lie among the assets of the application. */
public final class Files {
    public static AssetManager assets;

    public static byte[] read(String path) {
        try (InputStream in = assets.open(path)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(1024, in.available()));
            byte[] b = new byte[1 << 15];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("no file " + path, e);
        }
    }

    private Files() {}
}

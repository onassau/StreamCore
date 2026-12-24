package nl.streamcore;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Java on purpose: this runs in the test package's own process, without the app's Kotlin runtime. */
public class SyntheticTrailerProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return null; }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (!"index.m3u8".equals(name) && !"video.mp4".equals(name)) throw new FileNotFoundException();
        try {
            File copy = File.createTempFile("trailer", null, getContext().getCacheDir());
            try (InputStream in = getContext().getAssets().open("index.m3u8".equals(name) ? "trailer/index.txt" : "trailer/" + name); OutputStream out = new FileOutputStream(copy)) {
                byte[] buffer = new byte[8192];
                for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            }
            ParcelFileDescriptor result = ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY);
            copy.delete();
            return result;
        } catch (IOException e) { throw new FileNotFoundException(e.getMessage()); }
    }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}

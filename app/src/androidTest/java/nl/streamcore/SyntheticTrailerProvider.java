package nl.streamcore;

import android.content.ComponentName;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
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
    /** An app may switch its own components; the shell and the tested app may not. */
    @Override public Bundle call(String method, String arg, Bundle extras) {
        if (!"lists".equals(method)) return null;
        getContext().getPackageManager().setComponentEnabledSetting(new ComponentName(getContext(), SyntheticListService.class),
            "on".equals(arg) ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP);
        return Bundle.EMPTY;
    }
    @Override public String getType(Uri uri) { return null; }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        boolean separate = "separate".equals(uri.getPathSegments().get(0));
        if (!"index.m3u8".equals(name) && !"video.mp4".equals(name) && !(separate && ("video.m3u8".equals(name) || "audio.m3u8".equals(name) || "audio.mp4".equals(name)))) throw new FileNotFoundException();
        try {
            File copy = File.createTempFile("trailer", null, getContext().getCacheDir());
            try (InputStream in = getContext().getAssets().open((separate ? "trailer/separate/" : "trailer/") + name.replace(".m3u8", ".txt")); OutputStream out = new FileOutputStream(copy)) {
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

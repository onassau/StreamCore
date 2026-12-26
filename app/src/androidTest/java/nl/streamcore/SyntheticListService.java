package nl.streamcore;

import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * A stand-in for any list extension, in the test package's own process and without a network. Every request
 * with a field outside the contract is refused, so a passing test also shows that nothing else was sent.
 */
public class SyntheticListService extends Service {
    private static final int PAGES = 3;
    private static final String INDEX = "[{\"id\":\"f.synthetic\",\"title\":\"Synthetic Saga\"}]";
    /** The second film is set before the first. */
    private static final String SERIES = "{\"id\":\"f.synthetic\",\"title\":\"Synthetic Saga\",\"description\":\"\",\"items\":[ITEMS],"
        + "\"timeline\":[{\"externalId\":\"2\",\"label\":\"1942\"},{\"externalId\":\"1\",\"label\":\"\"}],\"note\":\"\",\"complete\":true,\"attribution\":\"Synthetische bron\"}";

    private static final String REF = "00000000-0000-4000-8000-000000000001";
    private static final Set<String> COMMON = new HashSet<>(Arrays.asList("version", "id", "apiIntervalMs", "language"));
    private final Messenger messenger = new Messenger(new Handler(Looper.getMainLooper()) {
        @Override public void handleMessage(Message msg) {
            if (msg.what == 11 || msg.what == 17 || msg.replyTo == null) return;
            Bundle in = msg.getData(), out = new Bundle();
            out.putInt("version", 2);
            out.putString("id", in.getString("id"));
            out.putInt("operation", msg.what);
            out.putString("status", answer(msg.what, in, out));
            Message reply = Message.obtain(null, 100);
            reply.setData(out);
            // "slow" never answers: the caller must not hang on it.
            if ("slow".equals(in.getString("list"))) return;
            try { msg.replyTo.send(reply); } catch (RemoteException ignored) { }
        }
    });
    @Override public IBinder onBind(Intent intent) { return messenger.getBinder(); }

    private static boolean only(Bundle in, String... keys) {
        Set<String> extra = new HashSet<>(in.keySet());
        extra.removeAll(COMMON);
        extra.removeAll(Arrays.asList(keys));
        return extra.isEmpty();
    }
    private String answer(int op, Bundle in, Bundle out) {
        // Only list requests say in which language the app itself is, and nothing but a plain code.
        String app = in.getString("appLanguage");
        if (op >= 12 && op <= 21 ? app == null || !app.matches("[a-z]{2}") : in.containsKey("appLanguage")) return "invalid";
        in.remove("appLanguage");
        switch (op) {
            case 8:
                if (!only(in, "features")) return "invalid";
                out.putString("extrasVersion", "1");
                out.putString("features", "stream.v1,link.v1");
                out.putString("providers", "[]");
                return "ok";
            case 9:
                if (!only(in, "titles", "kind", "year", "features")) return "invalid";
                boolean links = "link.v1".equals(in.getString("features"));
                out.putString("result", "{\"videos\":[" + (links ? "{\"ref\":\"" + REF + "\",\"source\":\"outside\",\"title\":\"Synthetic trailer\",\"type\":\"trailer\",\"language\":\"nl\",\"season\":null,\"seconds\":null,\"external\":true}" : "")
                    + "],\"outcomes\":{" + (links ? "\"outside\":\"ok\"" : "") + "}}");
                return "ok";
            case 10:
                if (!only(in, "ref") || !REF.equals(in.getString("ref"))) return "invalid";
                out.putParcelable("link", PendingIntent.getActivity(this, 0, new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.example.test/video")), PendingIntent.FLAG_IMMUTABLE));
                return "ok";
            case 12:
                if (!only(in)) return "invalid";
                out.putString("features", "lists.v1,episodes.v1,series.v1");
                out.putString("sources", "[{\"id\":\"lists\",\"label\":\"Testlijsten\",\"kind\":\"LIST\",\"search\":true,\"reference\":true,\"hint\":\"Synthetisch\",\"attribution\":\"Synthetische bron\",\"params\":[]}]");
                return "ok";
            case 13:
                if (!only(in, "source", "query", "options")) return "invalid";
                out.putString("lists", list("one", "Synthetic Science"));
                return "ok";
            case 14:
                if (!only(in, "source", "list")) return "invalid";
                if ("limited".equals(in.getString("list"))) return "rate_limit";
                out.putString("lists", list(in.getString("list"), "Synthetic Science"));
                return "ok";
            case 15: {
                if (!only(in, "source", "list", "page")) return "invalid";
                int page = in.getInt("page");
                if ("broken".equals(in.getString("list")) && page == 2) return "failed";
                StringBuilder rows = new StringBuilder();
                for (int i = 0; i < 100; i++) {
                    int n = (page - 1) * 100 + i;
                    if (i > 0) rows.append(',');
                    rows.append("{\"namespace\":\"synthetic\",\"externalId\":\"").append(n).append("\",\"kind\":\"MOVIE\",\"title\":\"Synthetic Film ").append(n)
                        .append("\",\"originalTitle\":null,\"year\":2001,\"released\":\"2001-02-03\",\"overview\":\"\",\"rating\":7.5,\"votes\":10,\"genres\":[],\"poster\":null,\"backdrop\":null}");
                }
                out.putString("page", "{\"items\":[" + rows + "],\"page\":" + page + ",\"pages\":" + PAGES + ",\"total\":" + PAGES * 100 + "}");
                return "ok";
            }
            case 19:
                if (!only(in, "namespace", "list") || !"synthetic".equals(in.getString("namespace"))) return "invalid";
                out.putString("schedule", "{\"ended\":false,\"complete\":true,\"seasons\":[{\"season\":1,\"episodes\":[[1,\"2020-01-01\",\"Een\"],[2,\"2020-01-08\",\"Twee\"]]},{\"season\":2,\"episodes\":[[1,\"2099-01-01\",\"\"]]}]}");
                return "ok";
            case 20: {
                boolean film = in.containsKey("externalId");
                if (film ? !only(in, "namespace", "externalId") || !"synthetic".equals(in.getString("namespace")) : !only(in, "list")) return "invalid";
                // A film without a series: a good answer without contents.
                if (film && !"1".equals(in.getString("externalId"))) return "ok";
                StringBuilder films = new StringBuilder();
                for (int i = 1; i <= 2; i++)
                    films.append(i > 1 ? "," : "").append("{\"namespace\":\"synthetic\",\"externalId\":\"").append(i).append("\",\"kind\":\"MOVIE\",\"title\":\"Synthetic Film ").append(i)
                        .append("\",\"originalTitle\":null,\"year\":2001,\"released\":\"2001-02-0").append(i).append("\",\"overview\":\"\",\"rating\":7.5,\"votes\":10,\"genres\":[],\"poster\":null,\"backdrop\":null}");
                out.putString("series", SERIES.replace("ITEMS", films));
                return "ok";
            }
            case 21:
                if (!only(in)) return "invalid";
                out.putString("index", INDEX);
                return "ok";
            default: return "invalid";
        }
    }
    private static String list(String id, String title) {
        return "[{\"source\":\"lists\",\"id\":\"" + id + "\",\"title\":\"" + title + "\",\"description\":\"\",\"kind\":\"LIST\",\"items\":" + PAGES * 100 + ",\"creator\":null}]";
    }
}

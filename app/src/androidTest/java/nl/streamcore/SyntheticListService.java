package nl.streamcore;

import android.app.Service;
import android.content.Intent;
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
    private static final Set<String> COMMON = new HashSet<>(Arrays.asList("version", "id", "apiIntervalMs", "language"));
    private final Messenger messenger = new Messenger(new Handler(Looper.getMainLooper()) {
        @Override public void handleMessage(Message msg) {
            if (msg.what == 17 || msg.replyTo == null) return;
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
    private static String answer(int op, Bundle in, Bundle out) {
        switch (op) {
            case 12:
                if (!only(in)) return "invalid";
                out.putString("features", "lists.v1,episodes.v1");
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
            default: return "invalid";
        }
    }
    private static String list(String id, String title) {
        return "[{\"source\":\"lists\",\"id\":\"" + id + "\",\"title\":\"" + title + "\",\"description\":\"\",\"kind\":\"LIST\",\"items\":" + PAGES * 100 + ",\"creator\":null}]";
    }
}

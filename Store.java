package br.alertacripto;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Guarda as moedas e o estado do monitor no próprio celular. */
public final class Store {
    private Store() {}

    private static final String PREF = "alerta_cripto";
    private static final Object LOCK = new Object();

    public interface Updater {
        void apply(Coin coin);
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static List<Coin> load(Context c) {
        synchronized (LOCK) {
            return loadLocked(c);
        }
    }

    private static List<Coin> loadLocked(Context c) {
        List<Coin> list = new ArrayList<>();
        String s = sp(c).getString("coins", "[]");
        try {
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null) list.add(Coin.fromJson(o));
            }
        } catch (Exception e) {
            // lista vazia
        }
        return list;
    }

    private static void saveLocked(Context c, List<Coin> list) {
        JSONArray a = new JSONArray();
        for (Coin x : list) a.put(x.toJson());
        sp(c).edit().putString("coins", a.toString()).apply();
    }

    public static long nextId(Context c) {
        synchronized (LOCK) {
            long id = sp(c).getLong("next_id", 1);
            sp(c).edit().putLong("next_id", id + 1).apply();
            return id;
        }
    }

    public static void add(Context c, Coin coin) {
        synchronized (LOCK) {
            List<Coin> list = loadLocked(c);
            list.add(coin);
            saveLocked(c, list);
        }
    }

    public static void remove(Context c, long id) {
        synchronized (LOCK) {
            List<Coin> list = loadLocked(c);
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).id == id) {
                    list.remove(i);
                    break;
                }
            }
            saveLocked(c, list);
        }
    }

    public static void update(Context c, long id, Updater u) {
        synchronized (LOCK) {
            List<Coin> list = loadLocked(c);
            for (Coin x : list) {
                if (x.id == id) {
                    u.apply(x);
                    break;
                }
            }
            saveLocked(c, list);
        }
    }

    public static void setLastPrice(Context c, long id, final double price) {
        update(c, id, new Updater() {
            @Override
            public void apply(Coin coin) {
                coin.lastPrice = price;
            }
        });
    }

    /** Marca o alerta como disparado. Devolve true só se ainda não estava marcado. */
    public static boolean markFired(Context c, long id, double target) {
        synchronized (LOCK) {
            List<Coin> list = loadLocked(c);
            for (Coin x : list) {
                if (x.id == id) {
                    if (Util.has(x.fired, target)) return false;
                    x.fired.add(target);
                    saveLocked(c, list);
                    return true;
                }
            }
            return false;
        }
    }

    public static void setLastCheck(Context c, long millis) {
        sp(c).edit().putLong("last_check", millis).apply();
    }

    public static long getLastCheck(Context c) {
        return sp(c).getLong("last_check", 0);
    }

    public static int getInterval(Context c) {
        return sp(c).getInt("interval", 15);
    }

    public static void setInterval(Context c, int seconds) {
        sp(c).edit().putInt("interval", seconds).apply();
    }
}

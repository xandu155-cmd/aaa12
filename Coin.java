package br.alertacripto;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Uma moeda cadastrada pelo usuário. */
public class Coin {
    public long id;
    public String chain = "";
    public String address = "";
    public String symbol = "";
    public String name = "";
    public String image = "";
    public double qty;
    public double buy;
    public double lastPrice;
    public List<Double> targets = new ArrayList<>();
    public List<Double> fired = new ArrayList<>();

    public String key() {
        return chain + ":" + address.toLowerCase(Locale.ROOT);
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("chain", chain);
            o.put("address", address);
            o.put("symbol", symbol);
            o.put("name", name);
            o.put("image", image);
            o.put("qty", qty);
            o.put("buy", buy);
            o.put("lastPrice", lastPrice);
            o.put("targets", toArr(targets));
            o.put("fired", toArr(fired));
        } catch (Exception e) {
            // ignora
        }
        return o;
    }

    public static Coin fromJson(JSONObject o) {
        Coin c = new Coin();
        c.id = o.optLong("id", 0);
        c.chain = o.optString("chain", "");
        c.address = o.optString("address", "");
        c.symbol = o.optString("symbol", "");
        c.name = o.optString("name", "");
        c.image = o.optString("image", "");
        c.qty = o.optDouble("qty", 0);
        c.buy = o.optDouble("buy", 0);
        c.lastPrice = o.optDouble("lastPrice", 0);
        c.targets = fromArr(o.optJSONArray("targets"));
        c.fired = fromArr(o.optJSONArray("fired"));
        return c;
    }

    private static JSONArray toArr(List<Double> l) {
        JSONArray a = new JSONArray();
        for (Double d : l) {
            try {
                a.put(d.doubleValue());
            } catch (Exception e) {
                // ignora
            }
        }
        return a;
    }

    private static List<Double> fromArr(JSONArray a) {
        List<Double> l = new ArrayList<>();
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                l.add(a.optDouble(i, 0));
            }
        }
        return l;
    }
}

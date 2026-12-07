package br.alertacripto;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Consulta de preços: DexScreener primeiro, GeckoTerminal como reserva. */
public final class Api {
    private Api() {}

    static final String DS = "https://api.dexscreener.com";
    static final String GT = "https://api.geckoterminal.com/api/v2";
    static final String UA = "Mozilla/5.0 (Linux; Android 13) AlertaCripto/1.0";
    static final String[] EVM = {"ethereum", "bsc", "base", "arbitrum", "polygon", "avalanche", "optimism"};

    /** Último problema de rede (vazio se tudo certo). */
    public static volatile String lastError = "";

    static String gtNet(String chain) {
        switch (chain) {
            case "ethereum": return "eth";
            case "bsc": return "bsc";
            case "solana": return "solana";
            case "base": return "base";
            case "arbitrum": return "arbitrum";
            case "polygon": return "polygon_pos";
            case "avalanche": return "avax";
            case "optimism": return "optimism";
            default: return null;
        }
    }

    static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    static String join(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(enc(l.get(i)));
        }
        return sb.toString();
    }

    static double num(String s) {
        if (s == null || s.isEmpty() || "null".equals(s)) return Double.NaN;
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /** Faz GET e devolve o corpo, ou null em caso de erro (404 não conta como erro de rede). */
    static String get(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "application/json");
            int code = c.getResponseCode();
            if (code == 404) return null;
            if (code != 200) {
                lastError = "HTTP " + code + " (" + c.getURL().getHost() + ")";
                return null;
            }
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
            }
            in.close();
            return bo.toString("UTF-8");
        } catch (Exception e) {
            lastError = "sem conexão (" + e.getClass().getSimpleName() + ")";
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    static JSONArray pairsOf(String body) {
        if (body == null) return new JSONArray();
        try {
            body = body.trim();
            if (body.startsWith("[")) return new JSONArray(body);
            JSONObject o = new JSONObject(body);
            JSONArray a = o.optJSONArray("pairs");
            return a != null ? a : new JSONArray();
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    /** Junta em "out" o melhor preço de cada token procurado (em "want", minúsculo) dentro dos pares. */
    static void collect(JSONArray pairs, Set<String> want, Map<String, Quote> out) {
        for (int i = 0; i < pairs.length(); i++) {
            JSONObject p = pairs.optJSONObject(i);
            if (p == null) continue;
            double px = num(p.optString("priceUsd", ""));
            if (!(px > 0)) continue;
            JSONObject base = p.optJSONObject("baseToken");
            JSONObject quote = p.optJSONObject("quoteToken");
            JSONObject side = null;
            boolean isBase = false;
            if (base != null && want.contains(base.optString("address", "").toLowerCase(Locale.ROOT))) {
                side = base;
                isBase = true;
            } else if (quote != null && want.contains(quote.optString("address", "").toLowerCase(Locale.ROOT))) {
                side = quote;
            }
            if (side == null) continue;
            double price = px;
            if (!isBase) {
                double pn = num(p.optString("priceNative", ""));
                if (!(pn > 0)) continue;
                price = px / pn;
            }
            if (!(price > 0)) continue;
            JSONObject liqO = p.optJSONObject("liquidity");
            double liq = liqO != null ? liqO.optDouble("usd", 0) : 0;
            String chain = p.optString("chainId", "");
            String addr = side.optString("address", "");
            String k = chain + ":" + addr.toLowerCase(Locale.ROOT);
            Quote old = out.get(k);
            if (old != null && ((old.isBase && !isBase) || (old.isBase == isBase && old.liq >= liq))) continue;
            Quote q = new Quote();
            q.chain = chain;
            q.address = addr;
            q.symbol = side.optString("symbol", "");
            q.name = side.optString("name", "");
            q.price = price;
            q.liq = liq;
            q.isBase = isBase;
            q.url = p.optString("url", "");
            JSONObject info = p.optJSONObject("info");
            if (info != null) {
                String im = info.optString("imageUrl", "");
                if (!im.isEmpty() && !"null".equals(im)) q.image = im;
            }
            out.put(k, q);
        }
    }

    static Quote best(Map<String, Quote> out) {
        Quote b = null;
        for (Quote q : out.values()) {
            if (b == null || (q.isBase && !b.isBase) || (q.isBase == b.isBase && q.liq > b.liq)) b = q;
        }
        return b;
    }

    /** Converte um item da GeckoTerminal ("data") em Quote. */
    static Quote gtQuote(String chain, JSONObject d) {
        if (d == null) return null;
        JSONObject a = d.optJSONObject("attributes");
        if (a == null) return null;
        double price = num(a.optString("price_usd", ""));
        if (!(price > 0)) return null;
        Quote q = new Quote();
        q.chain = chain;
        q.address = a.optString("address", "");
        q.symbol = a.optString("symbol", "");
        q.name = a.optString("name", "");
        q.price = price;
        double liq = num(a.optString("total_reserve_in_usd", ""));
        q.liq = Double.isNaN(liq) ? 0 : liq;
        String im = a.optString("image_url", "");
        if (!im.isEmpty() && !"null".equals(im) && !im.contains("missing")) q.image = im;
        q.url = "https://www.geckoterminal.com/" + gtNet(chain) + "/tokens/" + q.address;
        return q;
    }

    /** Procura a moeda pelo endereço do contrato, em qualquer rede. */
    public static Quote lookup(String addr) {
        lastError = "";
        addr = addr == null ? "" : addr.trim();
        if (addr.isEmpty()) return null;
        Set<String> want = new HashSet<>();
        want.add(addr.toLowerCase(Locale.ROOT));
        Map<String, Quote> out = new HashMap<>();

        // 1) DexScreener: busca geral
        collect(pairsOf(get(DS + "/latest/dex/search?q=" + enc(addr))), want, out);
        Quote b = best(out);
        if (b != null) return b;

        // 2) GeckoTerminal: endereço 0x = redes EVM; senão = Solana
        boolean evm = addr.matches("0x[0-9a-fA-F]{40}");
        String[] chains = evm ? EVM : new String[]{"solana"};
        for (String ch : chains) {
            String body = get(GT + "/networks/" + gtNet(ch) + "/tokens/" + enc(addr));
            if (body != null) {
                try {
                    Quote q = gtQuote(ch, new JSONObject(body).optJSONObject("data"));
                    if (q != null) return q;
                } catch (Exception e) {
                    // segue para a próxima rede
                }
            }
        }

        // 3) DexScreener rede por rede
        for (String ch : chains) {
            collect(pairsOf(get(DS + "/tokens/v1/" + ch + "/" + enc(addr))), want, out);
            b = best(out);
            if (b != null) return b;
        }
        return null;
    }

    /** Preço atual de várias moedas. Chave do mapa: Coin.key(). */
    public static Map<String, Quote> prices(List<Coin> coins) {
        Map<String, Quote> result = new HashMap<>();
        Map<String, List<String>> byChain = new LinkedHashMap<>();
        for (Coin c : coins) {
            List<String> l = byChain.get(c.chain);
            if (l == null) {
                l = new ArrayList<>();
                byChain.put(c.chain, l);
            }
            if (!l.contains(c.address)) l.add(c.address);
        }
        for (Map.Entry<String, List<String>> e : byChain.entrySet()) {
            String chain = e.getKey();
            List<String> addrs = e.getValue();
            for (int i = 0; i < addrs.size(); i += 30) {
                List<String> part = new ArrayList<>(addrs.subList(i, Math.min(addrs.size(), i + 30)));
                Set<String> want = new HashSet<>();
                for (String a : part) want.add(a.toLowerCase(Locale.ROOT));
                Map<String, Quote> got = new HashMap<>();
                collect(pairsOf(get(DS + "/tokens/v1/" + chain + "/" + join(part))), want, got);

                List<String> missing = new ArrayList<>();
                for (String a : part) {
                    if (!got.containsKey(chain + ":" + a.toLowerCase(Locale.ROOT))) missing.add(a);
                }
                String net = gtNet(chain);
                if (!missing.isEmpty() && net != null) {
                    String body = get(GT + "/networks/" + net + "/tokens/multi/" + join(missing));
                    if (body != null) {
                        try {
                            JSONArray data = new JSONObject(body).optJSONArray("data");
                            if (data != null) {
                                for (int k = 0; k < data.length(); k++) {
                                    Quote q = gtQuote(chain, data.optJSONObject(k));
                                    if (q != null) got.put(chain + ":" + q.address.toLowerCase(Locale.ROOT), q);
                                }
                            }
                        } catch (Exception ex) {
                            // ignora
                        }
                    }
                }
                result.putAll(got);
            }
        }
        return result;
    }
}

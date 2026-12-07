package br.alertacripto;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int GREEN = 0xFF22C55E;
    private static final int RED = 0xFFEF4444;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFF9CA3AF;
    private static final int BG = 0xFF0E1116;
    private static final int CARD = 0xFF1A1F29;
    private static final int[] INTERVALS = {10, 15, 30, 60};

    private LinearLayout listBox;
    private ScrollView scroller;
    private TextView status;
    private Button btnBattery;
    private Button btnInterval;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final Map<String, Quote> px = new HashMap<>();
    private boolean resumed = false;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!resumed) return;
            refreshPrices();
            handler.postDelayed(this, 5000);
        }
    };

    // ------------------------------------------------------------------ ciclo de vida

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Notifier.ensureChannels(this);
        buildUi();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        render();
        if (!Store.load(this).isEmpty()) MonitorService.start(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        btnBattery.setVisibility(batteryOk() ? View.GONE : View.VISIBLE);
        updateIntervalText();
        render();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        resumed = false;
        handler.removeCallbacks(ticker);
        super.onPause();
    }

    // ------------------------------------------------------------------ tela

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView tv(String text, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    private Button button(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTransformationMethod(null);
        return b;
    }

    private EditText edit(String hint, boolean numeric) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setTextColor(WHITE);
        e.setHintTextColor(GRAY);
        if (numeric) e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        return e;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private LinearLayout.LayoutParams margins(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.setMargins(dp(l), dp(t), dp(r), dp(b));
        return lp;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setFitsSystemWindows(true);

        TextView title = tv("🚀 Alerta Cripto", 22, WHITE, true);
        title.setPadding(dp(16), dp(16), dp(16), dp(4));
        root.addView(title);

        status = tv("", 13, GRAY, false);
        status.setPadding(dp(16), dp(0), dp(16), dp(8));
        status.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                MonitorService.start(MainActivity.this);
                toast("Ativando o monitor...");
            }
        });
        root.addView(status);

        btnBattery = button("⚡ Permitir rodar em segundo plano (importante)");
        btnBattery.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askBattery();
            }
        });
        root.addView(btnBattery, margins(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12, 0, 12, 0));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button add = button("+ Adicionar moeda");
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addDialog();
            }
        });
        Button test = button("Testar alerta");
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Notifier.sendTest(MainActivity.this);
                toast("Alerta de teste enviado. Deve aparecer e tocar.");
            }
        });
        row.addView(add, margins(0, ViewGroup.LayoutParams.WRAP_CONTENT, 12, 0, 4, 0));
        row.addView(test, margins(0, ViewGroup.LayoutParams.WRAP_CONTENT, 4, 0, 12, 0));
        ((LinearLayout.LayoutParams) add.getLayoutParams()).weight = 1f;
        ((LinearLayout.LayoutParams) test.getLayoutParams()).weight = 1f;
        root.addView(row);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        btnInterval = button("");
        btnInterval.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cycleInterval();
            }
        });
        Button help = button("Ajuda");
        help.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                helpDialog();
            }
        });
        row2.addView(btnInterval, margins(0, ViewGroup.LayoutParams.WRAP_CONTENT, 12, 0, 4, 0));
        row2.addView(help, margins(0, ViewGroup.LayoutParams.WRAP_CONTENT, 4, 0, 12, 0));
        ((LinearLayout.LayoutParams) btnInterval.getLayoutParams()).weight = 2f;
        ((LinearLayout.LayoutParams) help.getLayoutParams()).weight = 1f;
        root.addView(row2);

        scroller = new ScrollView(this);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        scroller.addView(listBox);
        root.addView(scroller, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    private void render() {
        final int keepY = scroller.getScrollY();
        listBox.removeAllViews();
        List<Coin> coins = Store.load(this);
        if (coins.isEmpty()) {
            TextView t = tv("Nenhuma moeda ainda.\n\nToque em \"+ Adicionar moeda\", cole o endereço do contrato e informe quanto você comprou e a que preço.", 15, GRAY, false);
            t.setPadding(dp(20), dp(30), dp(20), dp(10));
            listBox.addView(t);
        } else {
            for (Coin c : coins) listBox.addView(card(c));
        }
        scroller.post(new Runnable() {
            @Override
            public void run() {
                scroller.scrollTo(0, keepY);
            }
        });
        updateStatus();
    }

    private View card(final Coin c) {
        Quote q = px.get(c.key());
        double price = (q != null && q.price > 0) ? q.price : c.lastPrice;

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setBackground(rounded(CARD, 14));
        card.setLayoutParams(margins(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12, 6, 12, 6));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        ImageView iv = new ImageView(this);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        iv.setBackground(rounded(0xFF2A3140, 24));
        ImageLoader.load(c.image, iv);
        top.addView(iv);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), 0, 0, 0);

        col.addView(tv(c.symbol + "  ·  " + c.chain, 18, WHITE, true));
        String precoTxt = price > 0 ? Util.usd(price) : "buscando...";
        col.addView(tv("Preço: " + precoTxt + "   (comprou a " + Util.usd(c.buy) + ")", 13, GRAY, false));

        if (price > 0 && c.buy > 0) {
            double pct = (price / c.buy - 1) * 100;
            double value = price * c.qty;
            double cost = c.buy * c.qty;
            int color = pct >= 0 ? GREEN : RED;
            col.addView(tv((pct >= 0 ? "🟢 " : "🔴 ") + Util.fmtPct(pct), 20, color, true));
            col.addView(tv("Valor: " + Util.usd(value) + "  |  Lucro: " + Util.usd(value - cost), 13, WHITE, false));
        }
        top.addView(col);
        card.addView(top);

        StringBuilder sb = new StringBuilder("Alertas: ");
        for (Double t : c.targets) {
            sb.append(Util.has(c.fired, t) ? "✅" : "⏳").append(Util.fmtTarget(t)).append("%  ");
        }
        TextView tg = tv(sb.toString(), 13, GRAY, false);
        tg.setPadding(0, dp(10), 0, dp(4));
        card.addView(tg);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button bAlerts = button("Alertas");
        bAlerts.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editTargets(c);
            }
        });
        Button bDel = button("Remover");
        bDel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmRemove(c);
            }
        });
        btns.addView(bAlerts, margins(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 4, 0));
        btns.addView(bDel, margins(0, ViewGroup.LayoutParams.WRAP_CONTENT, 4, 0, 0, 0));
        ((LinearLayout.LayoutParams) bAlerts.getLayoutParams()).weight = 1f;
        ((LinearLayout.LayoutParams) bDel.getLayoutParams()).weight = 1f;
        card.addView(btns);
        return card;
    }

    private void updateStatus() {
        List<Coin> coins = Store.load(this);
        if (coins.isEmpty()) {
            status.setTextColor(GRAY);
            status.setText("Nenhuma moeda cadastrada.");
            return;
        }
        long last = Store.getLastCheck(this);
        long ageS = (System.currentTimeMillis() - last) / 1000;
        boolean alive = last > 0 && ageS <= Store.getInterval(this) * 3L + 30;
        if (alive) {
            status.setTextColor(GREEN);
            status.setText("🟢 Monitorando em segundo plano • última checagem há " + ageS + " s");
        } else {
            status.setTextColor(RED);
            status.setText("🔴 Monitor parado ou iniciando • toque aqui para ativar");
        }
    }

    private void refreshPrices() {
        pool.execute(new Runnable() {
            @Override
            public void run() {
                List<Coin> coins = Store.load(MainActivity.this);
                if (coins.isEmpty()) return;
                final Map<String, Quote> r = Api.prices(coins);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!resumed) return;
                        px.clear();
                        px.putAll(r);
                        render();
                    }
                });
            }
        });
    }

    // ------------------------------------------------------------------ adicionar moeda

    private void addDialog() {
        final Quote[] found = new Quote[1];

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));

        final EditText etAddr = edit("Endereço do contrato (cole aqui)", false);
        final Button btnFind = button("Buscar moeda");
        final TextView tvFound = tv("", 14, GRAY, false);
        final ImageView ivFound = new ImageView(this);
        ivFound.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        final EditText etQty = edit("Quantidade de tokens que você comprou", true);
        final EditText etBuy = edit("Preço pago por token (em US$)", true);
        final Button btnNow = button("Usar o preço atual como preço de compra");
        final EditText etTotal = edit("...ou total gasto (em US$)", true);
        final EditText etTargets = edit("Alertas em % (ex: 200 500 1000)", false);
        etTargets.setText("200 500 1000");

        box.addView(etAddr);
        box.addView(btnFind);
        box.addView(ivFound);
        box.addView(tvFound);
        box.addView(etQty);
        box.addView(etBuy);
        box.addView(btnNow);
        box.addView(etTotal);
        box.addView(etTargets);

        ScrollView sc = new ScrollView(this);
        sc.addView(box);

        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Adicionar moeda")
                .setView(sc)
                .setPositiveButton("Salvar", null)
                .setNegativeButton("Cancelar", null)
                .create();

        btnFind.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final String a = etAddr.getText().toString().trim();
                if (a.isEmpty()) {
                    toast("Cole o endereço do contrato.");
                    return;
                }
                tvFound.setTextColor(GRAY);
                tvFound.setText("Buscando...");
                found[0] = null;
                btnFind.setEnabled(false);
                pool.execute(new Runnable() {
                    @Override
                    public void run() {
                        final Quote q = Api.lookup(a);
                        final String err = Api.lastError;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                btnFind.setEnabled(true);
                                if (q == null) {
                                    tvFound.setTextColor(RED);
                                    tvFound.setText("Não achei essa moeda. Confira o endereço."
                                            + (err.isEmpty() ? "" : "\nDetalhe: " + err));
                                    ivFound.setImageDrawable(null);
                                } else {
                                    found[0] = q;
                                    tvFound.setTextColor(GREEN);
                                    tvFound.setText("✅ " + q.name + " (" + q.symbol + ")\nRede: " + q.chain
                                            + "  •  Preço agora: " + Util.usd(q.price));
                                    ImageLoader.load(q.image, ivFound);
                                }
                            }
                        });
                    }
                });
            }
        });

        btnNow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (found[0] == null) {
                    toast("Primeiro toque em \"Buscar moeda\".");
                    return;
                }
                etBuy.setText(String.format(Locale.US, "%." + 12 + "f", found[0].price));
            }
        });

        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Quote q = found[0];
                if (q == null) {
                    toast("Primeiro toque em \"Buscar moeda\".");
                    return;
                }
                double qty = Util.parseNumber(etQty.getText().toString());
                if (!(qty > 0)) {
                    toast("Informe a quantidade que você comprou.");
                    return;
                }
                double buy = Util.parseNumber(etBuy.getText().toString());
                if (!(buy > 0)) {
                    double total = Util.parseNumber(etTotal.getText().toString());
                    if (total > 0) buy = total / qty;
                }
                if (!(buy > 0)) {
                    toast("Informe o preço pago por token ou o total gasto.");
                    return;
                }
                List<Double> targets = Util.parseTargets(etTargets.getText().toString());
                if (targets.isEmpty()) {
                    toast("Informe ao menos um alerta (ex: 200 500 1000).");
                    return;
                }
                String key = q.chain + ":" + q.address.toLowerCase(Locale.ROOT);
                for (Coin existing : Store.load(MainActivity.this)) {
                    if (existing.key().equals(key)) {
                        toast("Essa moeda já está na lista.");
                        return;
                    }
                }

                Coin coin = new Coin();
                coin.id = Store.nextId(MainActivity.this);
                coin.chain = q.chain;
                coin.address = q.address;
                coin.symbol = q.symbol;
                coin.name = q.name;
                coin.image = q.image;
                coin.qty = qty;
                coin.buy = buy;
                coin.lastPrice = q.price;
                coin.targets = targets;
                double pct = (q.price / buy - 1) * 100;
                for (Double t : targets) {
                    if (pct >= t) coin.fired.add(t);
                }
                Store.add(MainActivity.this, coin);
                MonitorService.start(MainActivity.this);
                dlg.dismiss();
                if (!coin.fired.isEmpty()) {
                    toast("Alguns alertas já estavam ultrapassados e foram marcados como feitos.");
                }
                render();
                refreshPrices();
            }
        });
    }

    // ------------------------------------------------------------------ alertas e remoção

    private void editTargets(final Coin c) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        final EditText et = edit("Alertas em % (ex: 200 500 1000)", false);
        StringBuilder sb = new StringBuilder();
        for (Double t : c.targets) sb.append(Util.fmtTarget(t)).append(' ');
        et.setText(sb.toString().trim());
        box.addView(et);

        new AlertDialog.Builder(this)
                .setTitle("Alertas de " + c.symbol)
                .setMessage("Você recebe um alerta quando a alta passar de cada valor.")
                .setView(box)
                .setPositiveButton("Salvar", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        final List<Double> t = Util.parseTargets(et.getText().toString());
                        if (t.isEmpty()) {
                            toast("Informe ao menos um alerta.");
                            return;
                        }
                        Quote q = px.get(c.key());
                        double price = (q != null && q.price > 0) ? q.price : c.lastPrice;
                        final double pct = (price > 0 && c.buy > 0) ? (price / c.buy - 1) * 100 : 0;
                        Store.update(MainActivity.this, c.id, new Store.Updater() {
                            @Override
                            public void apply(Coin coin) {
                                java.util.List<Double> keep = new java.util.ArrayList<>();
                                for (Double x : t) {
                                    if (Util.has(coin.fired, x) || pct >= x) keep.add(x);
                                }
                                coin.targets = t;
                                coin.fired = keep;
                            }
                        });
                        render();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void confirmRemove(final Coin c) {
        new AlertDialog.Builder(this)
                .setTitle("Remover " + c.symbol + "?")
                .setMessage("A moeda e os alertas dela serão apagados.")
                .setPositiveButton("Remover", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        Store.remove(MainActivity.this, c.id);
                        if (Store.load(MainActivity.this).isEmpty()) MonitorService.stop(MainActivity.this);
                        render();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ------------------------------------------------------------------ configurações

    private void updateIntervalText() {
        btnInterval.setText("Checar a cada " + Store.getInterval(this) + " s (toque para mudar)");
    }

    private void cycleInterval() {
        int cur = Store.getInterval(this);
        int next = INTERVALS[0];
        for (int i = 0; i < INTERVALS.length; i++) {
            if (INTERVALS[i] == cur) {
                next = INTERVALS[(i + 1) % INTERVALS.length];
                break;
            }
        }
        Store.setInterval(this, next);
        updateIntervalText();
        toast("Intervalo: " + next + " s. Menos segundos = mais rápido, mas gasta mais bateria.");
    }

    private boolean batteryOk() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        return pm == null || pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void askBattery() {
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Exception e2) {
                toast("Abra Configurações > Apps > Alerta Cripto > Bateria e escolha Sem restrições.");
            }
        }
    }

    private void helpDialog() {
        String msg = "Para o alerta chegar com o app fechado:\n\n"
                + "1. Toque em \"Permitir rodar em segundo plano\" e aceite.\n\n"
                + "2. Xiaomi/POCO/Redmi: Configurações > Apps > Alerta Cripto > Início automático (ligar) e Economia de bateria > Sem restrições.\n\n"
                + "3. Na tela de apps recentes, mantenha o app TRAVADO (segure o card e toque no cadeado).\n\n"
                + "4. Não use \"Forçar parada\" nem \"Limpar tudo\" que mate processos.\n\n"
                + "5. Mantenha as notificações do app ligadas.\n\n"
                + "A notificação fixa \"Alerta Cripto ativo\" é normal: é ela que mantém o monitor funcionando.";
        new AlertDialog.Builder(this)
                .setTitle("Ajuda")
                .setMessage(msg)
                .setPositiveButton("Abrir configurações do app", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        try {
                            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                            i.setData(Uri.parse("package:" + getPackageName()));
                            startActivity(i);
                        } catch (Exception e) {
                            toast("Abra as configurações do celular manualmente.");
                        }
                    }
                })
                .setNegativeButton("Fechar", null)
                .show();
    }
}

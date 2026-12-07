package br.alertacripto;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Carrega a imagem da moeda (com cache em memória). */
final class ImageLoader {
    private ImageLoader() {}

    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(30);
    private static final ExecutorService EX = Executors.newFixedThreadPool(2);

    static void load(final String url, final ImageView iv) {
        if (url == null || url.isEmpty()) {
            iv.setImageDrawable(null);
            return;
        }
        Bitmap cached = CACHE.get(url);
        if (cached != null) {
            iv.setImageBitmap(cached);
            return;
        }
        iv.setImageDrawable(null);
        iv.setTag(url);
        EX.execute(new Runnable() {
            @Override
            public void run() {
                HttpURLConnection c = null;
                try {
                    c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(10000);
                    c.setRequestProperty("User-Agent", Api.UA);
                    InputStream in = c.getInputStream();
                    Bitmap raw = BitmapFactory.decodeStream(in);
                    in.close();
                    if (raw == null) return;
                    final Bitmap bm = Bitmap.createScaledBitmap(raw, 128, 128, true);
                    CACHE.put(url, bm);
                    iv.post(new Runnable() {
                        @Override
                        public void run() {
                            if (url.equals(iv.getTag())) iv.setImageBitmap(bm);
                        }
                    });
                } catch (Exception e) {
                    // sem imagem
                } finally {
                    if (c != null) c.disconnect();
                }
            }
        });
    }
}

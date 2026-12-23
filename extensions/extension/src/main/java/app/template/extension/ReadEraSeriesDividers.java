package app.template.extension;

import android.content.Context;
import android.net.Uri;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.View;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.xmlpull.v1.XmlPullParser;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Series grouping and section dividers for ReadEra's library RecyclerView. */
@SuppressWarnings("unused")
public final class ReadEraSeriesDividers {
    private static final String TAG = "readera_series_dividers";
    private static final Pattern TITLE_SERIES = Pattern.compile(
            "^(.+?)\\s*(?:#\\s*\\d+|\\(\\s*(?:book|volume|vol\\.?|#)?\\s*\\d+[^)]*\\)|[,;]?\\s*(?:book|volume|vol\\.?)\\s*\\d+).*$",
            Pattern.CASE_INSENSITIVE);
    private static final Map<String, String> SERIES_CACHE = new HashMap<>();
    private static volatile Context appContext;

    private ReadEraSeriesDividers() {}

    /** Called with the library adapter after its data lists were assigned. */
    public static void groupFromAdapter(Object adapter) {
        List<Object> docs = docsFrom(adapter);
        if (docs == null) return;
        int grouped = group(docs);
        // The adapter already notified before our hook ran, so redraw the sorted order.
        if (adapter instanceof RecyclerView.Adapter) {
            try {
                ((RecyclerView.Adapter<?>) adapter).notifyDataSetChanged();
            } catch (Throwable ignored) {
            }
        }
        android.util.Log.d("ReadEraSeriesDividers", "resolved series for " + grouped + "/" + docs.size() + " books");
    }

    /** Groups books by stored EPUB series metadata, falling back to title markers. Returns matching count. */
    @SuppressWarnings("unchecked")
    public static int group(List<?> books) {
        if (books == null || books.size() < 2) return 0;
        try {
            final List<Object> list = (List<Object>) books;
            int size = list.size();
            final String[] keys = new String[size];
            final Object[] items = new Object[size];
            int series = 0;
            for (int i = 0; i < size; i++) {
                items[i] = list.get(i);
                keys[i] = groupKey(items[i], true);
                if (!keys[i].isEmpty()) series++;
            }
            Integer[] order = new Integer[size];
            for (int i = 0; i < size; i++) order[i] = i;
            java.util.Arrays.sort(order, new Comparator<Integer>() {
                @Override public int compare(Integer a, Integer b) {
                    String ka = keys[a];
                    String kb = keys[b];
                    if (!ka.equals(kb)) {
                        if (ka.isEmpty()) return 1;
                        if (kb.isEmpty()) return -1;
                        return ka.compareToIgnoreCase(kb);
                    }
                    return a.compareTo(b);
                }
            });
            list.clear();
            for (int i : order) list.add(items[i]);
            return series;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static void attach(RecyclerView recycler) {
        if (recycler == null) return;
        if (appContext == null) appContext = recycler.getContext().getApplicationContext();
        if (recycler.getTag(TAG.hashCode()) != null) return;
        recycler.setTag(TAG.hashCode(), Boolean.TRUE);
        recycler.addItemDecoration(new DividerDecoration(recycler));
    }

    // ------------------------------------------------------------------
    // Series resolution
    // ------------------------------------------------------------------

    private static String groupKey(Object book, boolean allowParse) {
        return mergeKey(epubSeries(book, allowParse), title(book));
    }

    /** Metadata series is used verbatim; title markers are only a fallback. */
    static String mergeKey(String metadata, String title) {
        if (metadata != null && !metadata.trim().isEmpty()) return metadata.trim();
        return titleSeries(title);
    }

    private static String titleSeries(String title) {
        if (title == null || title.isEmpty()) return "";
        Matcher m = TITLE_SERIES.matcher(title);
        if (!m.matches()) return "";
        String key = m.group(1).trim();
        return key.length() >= 2 ? key : "";
    }

    private static String title(Object book) {
        if (book == null) return "";
        try {
            Object t = book.getClass().getMethod("w").invoke(book);
            return t instanceof String ? ((String) t).trim() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static Uri uri(Object book) {
        if (book == null) return null;
        try {
            Object u = book.getClass().getMethod("z").invoke(book);
            return u instanceof Uri ? (Uri) u : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String epubSeries(Object book, boolean allowParse) {
        Context ctx = appContext;
        Uri uri = uri(book);
        if (uri == null) return "";
        String cacheKey = uri.toString();
        synchronized (SERIES_CACHE) {
            String cached = SERIES_CACHE.get(cacheKey);
            if (cached != null) return cached;
        }
        if (!allowParse || ctx == null) return "";
        String found = "";
        try {
            InputStream in = ctx.getContentResolver().openInputStream(uri);
            if (in != null) found = readEpubSeries(in);
        } catch (Throwable ignored) {
        }
        synchronized (SERIES_CACHE) {
            if (SERIES_CACHE.size() > 1000) SERIES_CACHE.clear();
            SERIES_CACHE.put(cacheKey, found);
        }
        return found;
    }

    private static String readEpubSeries(InputStream stream) {
        ZipInputStream zip = null;
        try {
            zip = new ZipInputStream(stream);
            ZipEntry entry;
            int scanned = 0;
            byte[] buf = new byte[4096];
            while ((entry = zip.getNextEntry()) != null && scanned < 3) {
                String name = entry.getName() == null ? "" : entry.getName().toLowerCase(Locale.US);
                if (!entry.isDirectory() && name.endsWith(".opf")) {
                    scanned++;
                    StringBuilder xml = new StringBuilder();
                    int n;
                    while (xml.length() < 524288 && (n = zip.read(buf)) > 0) {
                        xml.append(new String(buf, 0, n, "UTF-8"));
                    }
                    String series = parseOpfSeries(xml.toString());
                    if (!series.isEmpty()) return series;
                }
            }
        } catch (Throwable ignored) {
        } finally {
            try { if (zip != null) zip.close(); } catch (Throwable ignored) {}
        }
        return "";
    }

    private static String parseOpfSeries(String xml) {
        try {
            XmlPullParser p = android.util.Xml.newPullParser();
            p.setInput(new java.io.StringReader(xml));
            Map<String, String> collections = new HashMap<>();
            String calibre = "";
            int type;
            while ((type = p.next()) != XmlPullParser.END_DOCUMENT) {
                if (type != XmlPullParser.START_TAG) continue;
                String tag = p.getName() == null ? "" : p.getName().toLowerCase(Locale.US);
                if (!"meta".equals(tag)) continue;
                String name = attr(p, "name");
                String property = attr(p, "property");
                String id = attr(p, "id");
                String refines = attr(p, "refines");
                String content = attr(p, "content");
                if ("calibre:series".equalsIgnoreCase(name) && content != null && !content.trim().isEmpty()) {
                    calibre = content.trim();
                } else if ("belongs-to-collection".equalsIgnoreCase(property)) {
                    String text = p.nextText();
                    if (text != null && !text.trim().isEmpty()) {
                        if (id != null && !id.isEmpty()) collections.put("#" + id, text.trim());
                        if (calibre.isEmpty()) calibre = text.trim();
                    }
                } else if ("collection-type".equalsIgnoreCase(property)
                        && "series".equalsIgnoreCase(content == null ? "" : content.trim())
                        && refines != null) {
                    String named = collections.get(refines);
                    if (named != null) calibre = named;
                }
            }
            return calibre;
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String attr(XmlPullParser p, String name) {
        for (int i = 0; i < p.getAttributeCount(); i++) {
            String n = p.getAttributeName(i);
            if (n != null && (name.equalsIgnoreCase(n) || n.toLowerCase(Locale.US).endsWith(":" + name))) {
                return p.getAttributeValue(i);
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Adapter reflection
    // ------------------------------------------------------------------

    private static Object field(Object owner, String name) {
        if (owner == null) return null;
        try {
            Field f = owner.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(owner);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Object> docsFrom(Object adapter) {
        if (adapter == null) return null;
        Object named = field(adapter, "e");
        if (named instanceof List) return (List<Object>) named;
        for (Field f : adapter.getClass().getDeclaredFields()) {
            if (!List.class.isAssignableFrom(f.getType())) continue;
            try {
                f.setAccessible(true);
                Object value = f.get(adapter);
                if (value instanceof List) {
                    List<?> list = (List<?>) value;
                    if (list.isEmpty() || (list.get(0) != null
                            && list.get(0).getClass().getName().startsWith("ha.d0"))) {
                        return (List<Object>) value;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static int firstDocPosition(RecyclerView.Adapter<?> adapter) {
        Object h = field(adapter, "h");
        if (h instanceof Integer) return Math.max(0, ((Integer) h) + 1);
        return 0;
    }

    // ------------------------------------------------------------------
    // Decoration
    // ------------------------------------------------------------------

    private static final class DividerDecoration extends RecyclerView.ItemDecoration {
        private final RecyclerView recycler;
        private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint();

        DividerDecoration(RecyclerView recycler) {
            this.recycler = recycler;
            textPaint.setColor(0xFF8A8A8A);
            textPaint.setTextSize(dp(13f));
            textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            fillPaint.setColor(0xFFD8D8D8);
        }

        private float dp(float v) {
            return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                    recycler.getResources().getDisplayMetrics());
        }

        private int spanCount() {
            RecyclerView.LayoutManager lm = recycler.getLayoutManager();
            if (lm instanceof GridLayoutManager) {
                return Math.max(1, ((GridLayoutManager) lm).getSpanCount());
            }
            return 1;
        }

        private int groupStart(List<?> docs, int index) {
            String key = groupKey(docs.get(index), false);
            if (key.isEmpty()) return index;
            int start = index;
            while (start > 0 && key.equals(groupKey(docs.get(start - 1), false))) start--;
            return start;
        }

        @Override
        public void getItemOffsets(Rect outRect, View view, RecyclerView parent, RecyclerView.State state) {
            outRect.top = 0;
            List<Object> docs = docsFrom(parent.getAdapter());
            int index = parent.getChildAdapterPosition(view) - firstDocPosition(parent.getAdapter());
            if (docs == null || index < 0 || index >= docs.size()) return;
            String key = groupKey(docs.get(index), false);
            if (key.isEmpty()) return;
            int start = groupStart(docs, index);
            int span = spanCount();
            // Offset every cell of the row where a series starts so the row stays aligned.
            if ((index / span) == (start / span)) outRect.top = Math.round(dp(40f));
        }

        @Override
        public void onDraw(Canvas canvas, RecyclerView parent, RecyclerView.State state) {
            List<Object> docs = docsFrom(parent.getAdapter());
            if (docs == null) return;
            int first = firstDocPosition(parent.getAdapter());
            for (int i = 0; i < parent.getChildCount(); i++) {
                View child = parent.getChildAt(i);
                int index = parent.getChildAdapterPosition(child) - first;
                if (index < 0 || index >= docs.size()) continue;
                if (groupStart(docs, index) != index) continue;
                String key = groupKey(docs.get(index), false);
                if (key.isEmpty()) continue;
                float left = parent.getPaddingLeft() + dp(16f);
                float right = parent.getWidth() - parent.getPaddingRight() - dp(16f);
                float baseline = child.getTop() - dp(40f) + dp(26f);
                canvas.drawText(key.toUpperCase(Locale.getDefault()), left, baseline, textPaint);
                canvas.drawRect(left, baseline + dp(7f), right, baseline + dp(8f), fillPaint);
            }
        }
    }
}

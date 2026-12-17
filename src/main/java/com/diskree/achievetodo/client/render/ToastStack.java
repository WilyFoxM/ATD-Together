package com.diskree.achievetodo.client.render;

import java.util.List;

/** Display positions only. Minecraft owns admission, horizontal animation and expiration. */
public final class ToastStack {
    private ToastStack() {}

    /** Space out simultaneous departures without extending the lifetimes of older toasts. */
    public static final class Timing {
        private long lastExpiry;

        public long duration(long now, double multiplier) {
            long lifetime = Math.max(Math.round(2800 * multiplier), lastExpiry + 350 - now);
            lastExpiry = now + lifetime;
            return lifetime;
        }

        public void reset() { lastExpiry = 0; }
    }

    public interface Row {
        int together$height();
        void together$position(int y);
    }

    public static void layout(List<? extends Row> rows, int top, int screenHeight) {
        if (rows.isEmpty()) return;
        int height = 0;
        for (Row row : rows) height += row.together$height();
        int gap = Math.clamp((screenHeight - top - height) / Math.max(1, rows.size() - 1), 0, 5);
        int y = Math.max(0, Math.min(top, screenHeight - height));
        // ToastManager appends new instances. Reusing its slot indices would leave gaps.
        for (int i = rows.size() - 1; i >= 0; i--) {
            Row row = rows.get(i);
            row.together$position(y);
            y += row.together$height() + gap;
        }
    }
}

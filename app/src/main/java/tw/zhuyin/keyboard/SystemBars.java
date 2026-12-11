package tw.zhuyin.keyboard;

import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

/** Edge-to-edge (targetSdk 35+): keep content clear of the status / navigation bars and keyboard. */
final class SystemBars {
    private SystemBars() {}

    /** Pads {@code v} by the system bars (and the on-screen keyboard if {@code ime}). */
    static void pad(final View v, final boolean top, final boolean ime) {
        final int l = v.getPaddingLeft(), t = v.getPaddingTop(), r = v.getPaddingRight(), b = v.getPaddingBottom();
        v.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets in) {
                int il, it, ir, ib;
                if (Build.VERSION.SDK_INT >= 30) {
                    int types = WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout();
                    if (ime) types |= WindowInsets.Type.ime();
                    android.graphics.Insets s = in.getInsets(types);
                    il = s.left;
                    it = s.top;
                    ir = s.right;
                    ib = s.bottom;
                } else {
                    il = in.getSystemWindowInsetLeft();
                    it = in.getSystemWindowInsetTop();
                    ir = in.getSystemWindowInsetRight();
                    ib = in.getSystemWindowInsetBottom();
                }
                view.setPadding(l + il, t + (top ? it : 0), r + ir, b + ib);
                return in;
            }
        });
        v.requestApplyInsets();
    }
}

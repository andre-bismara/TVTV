package com.andrebismara.tvtv;

import android.view.KeyEvent;
import android.widget.ListView;

/** Detects "hold OK" on the remote for the selected row of a list. */
public final class OkHold {
    private OkHold() {}

    public interface Callback {
        void onHold(int position);
    }

    /** Returns true when the event was a hold and has been handled. */
    public static boolean handle(KeyEvent e, ListView list, Callback cb) {
        if (list == null || !list.hasFocus()) return false;
        int k = e.getKeyCode();
        if (k != KeyEvent.KEYCODE_DPAD_CENTER && k != KeyEvent.KEYCODE_ENTER) return false;
        if (e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() < 1) return false;
        if (e.getRepeatCount() == 1) {
            int p = list.getSelectedItemPosition();
            if (p >= 0) {
                // Cancel the pending "click" so releasing OK does not also open the item.
                list.setPressed(false);
                cb.onHold(p);
            }
        }
        return true;
    }
}

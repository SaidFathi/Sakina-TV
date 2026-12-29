package com.gathin.tvpinlock;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Four-digit TV PIN panel following the supplied Google TV layout, with separate local credentials. */
final class PinPad extends FrameLayout {
    interface Submit { void accept(String pin); }
    private final TextView heading, prompt, message;
    private final TextView[] slots = new TextView[4];
    private final Button[] buttons = new Button[10];
    private final LinearLayout[] rows = new LinearLayout[4];
    private final RemoteIllustration remote;
    private final StringBuilder pin = new StringBuilder();
    private final Submit submit;
    private boolean blockBack, awaiting;
    private int selectedRow;

    PinPad(Context context, String instruction, Submit submit) {
        super(context);
        this.submit = submit;
        setBackgroundColor(0xFF101010);
        setFocusableInTouchMode(true);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int width = dm.widthPixels, height = dm.heightPixels;

        heading = label("تأكيد هويتك", 36, Color.WHITE);
        place(heading, width, height, .135f, .12f, .39f, .11f);

        TextView avatar = label("م", 25, 0xFF241C0C);
        avatar.setGravity(Gravity.CENTER);
        avatar.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        GradientDrawable badge = new GradientDrawable();
        badge.setColor(0xFFD7B454); badge.setShape(GradientDrawable.OVAL);
        avatar.setBackground(badge);
        place(avatar, width, height, .135f, .31f, .044f, .078f);
        TextView name = label("حساب التلفاز", 17, 0xFFEEEEEE);
        place(name, width, height, .192f, .31f, .28f, .04f);
        TextView detail = label("الواجهة الإسلامية", 13, 0xFF999999);
        place(detail, width, height, .192f, .35f, .28f, .04f);

        prompt = label(instruction, 13, 0xFFAAAAAA);
        prompt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        place(prompt, width, height, .55f, .12f, .36f, .05f);

        LinearLayout slotRow = new LinearLayout(context);
        slotRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < slots.length; i++) {
            TextView slot = new SlotView(context, i == 0);
            slot.setTextSize(22);
            slot.setTextColor(Color.WHITE);
            slot.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Math.round(width * .058f), dp(34));
            p.rightMargin = Math.round(width * .012f);
            slotRow.addView(slot, p);
            slots[i] = slot;
        }
        place(slotRow, width, height, .55f, .18f, .33f, .075f);

        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView forgot = pill("نسيت الرقم؟");
        TextView help = pill("مساعدة");
        actions.addView(forgot);
        LinearLayout.LayoutParams helpParams = new LinearLayout.LayoutParams(-2, dp(36));
        helpParams.leftMargin = dp(12);
        actions.addView(help, helpParams);
        forgot.setOnClickListener(v -> message("قفل محلي؛ لا يستعمل رقم Google. غيّر الرقم من إدارة القفل بعد فتحه."));
        help.setOnClickListener(v -> message("استخدم الأسهم وOK أو أزرار الأرقام في الريموت."));
        place(actions, width, height, .55f, .32f, .39f, .07f);

        remote = new RemoteIllustration(context);
        place(remote, width, height, .54f, .46f, .26f, .47f);

        LinearLayout keypad = new LinearLayout(context);
        keypad.setOrientation(LinearLayout.VERTICAL);
        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"", "0", ""}};
        for (int row = 0; row < 4; row++) {
            LinearLayout strip = new LinearLayout(context);
            strip.setOrientation(LinearLayout.HORIZONTAL);
            strip.setGravity(Gravity.CENTER);
            rows[row] = strip;
            for (int col = 0; col < 3; col++) {
                String key = keys[row][col];
                if (key.isEmpty()) {
                    strip.addView(new View(context), new LinearLayout.LayoutParams(dp(39), dp(48)));
                    continue;
                }
                int index = row == 3 ? 9 : row * 3 + col;
                Button button = new Button(context);
                button.setText(key);
                button.setTextSize(23);
                button.setTextColor(0xFF888888);
                button.setBackgroundColor(Color.TRANSPARENT);
                button.setPadding(0, 0, 0, 0);
                button.setId(View.generateViewId());
                button.setOnClickListener(v -> { selectedRow = index / 3; updateFocus(); press(key); });
                button.setOnFocusChangeListener((v, focused) -> updateFocus());
                button.setFocusableInTouchMode(true);
                strip.addView(button, new LinearLayout.LayoutParams(dp(39), dp(48)));
                buttons[index] = button;
            }
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-2, dp(50));
            rowParams.bottomMargin = dp(1);
            keypad.addView(strip, rowParams);
        }
        place(keypad, width, height, .84f, .51f, .14f, .39f);

        message = label("↑↓ لاختيار الصف · ← لليسار · OK للوسط · → لليمين", 13, 0xFFAAAAAA);
        place(message, width, height, .55f, .93f, .42f, .05f);
        post(() -> { buttons[1].requestFocus(); updateFocus(); });
    }

    private TextView label(String text, int size, int color) {
        TextView view = new TextView(getContext());
        view.setText(text); view.setTextSize(size); view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        return view;
    }

    private TextView pill(String text) {
        TextView view = label(text, 14, 0xFFAAAAAA);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(14), 0, dp(14), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF242424); bg.setCornerRadius(dp(32));
        view.setBackground(bg);
        view.setFocusable(false);
        return view;
    }

    private void place(View view, int width, int height, float x, float y, float w, float h) {
        LayoutParams p = new LayoutParams(Math.round(width * w), Math.round(height * h));
        p.leftMargin = Math.round(width * x);
        p.topMargin = Math.round(height * y);
        addView(view, p);
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    void title(String value) { prompt.setText(value); clear(); }
    void blockBack() { blockBack = true; }
    void message(String value) { message.setText(value); }
    void clear() {
        pin.setLength(0); awaiting = false;
        selectedRow = 0;
        for (TextView slot : slots) slot.setText("");
        post(() -> { buttons[1].requestFocus(); updateFocus(); });
    }

    private void press(String key) {
        if (awaiting || pin.length() >= 4) return;
        pin.append(key);
        for (int i = 0; i < slots.length; i++) slots[i].setText(i < pin.length() ? "●" : "");
        if (pin.length() == 4) {
            awaiting = true;
            String completed = pin.toString();
            post(() -> submit.accept(completed));
        }
    }

    // TV focus can land on the root after a screen wake or mouse interaction.
    // Handle the D-pad once for the whole panel, independent of the current child.
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.isCanceled()) return true;
        int code=event.getKeyCode();
        if (key(code,event)) return true;
        return super.dispatchKeyEvent(event);
    }

    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused && buttons[1]!=null){
            buttons[selectedRow==3?9:selectedRow*3+1].requestFocus();
            updateFocus();
        }
    }

    private boolean key(int code, KeyEvent event) {
        if (code == KeyEvent.KEYCODE_BACK && blockBack) {
            if (event.getAction() == KeyEvent.ACTION_UP) deleteDigit();
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (code == KeyEvent.KEYCODE_DPAD_UP) selectedRow = Math.max(0, selectedRow - 1);
                if (code == KeyEvent.KEYCODE_DPAD_DOWN) selectedRow = Math.min(3, selectedRow + 1);
                updateFocus();
            }
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT
                || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            if (event.getAction() == KeyEvent.ACTION_UP) {
                int row = selectedRow;
                if (row == 3) {
                    if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) press("0");
                } else {
                    int col = code == KeyEvent.KEYCODE_DPAD_LEFT ? 0
                            : code == KeyEvent.KEYCODE_DPAD_RIGHT ? 2 : 1;
                    press(buttons[row * 3 + col].getText().toString());
                }
            }
            return true;
        }
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) {
            if (event.getAction() == KeyEvent.ACTION_UP) press(Integer.toString(code - KeyEvent.KEYCODE_0));
            return true;
        }
        if (code>=KeyEvent.KEYCODE_NUMPAD_0 && code<=KeyEvent.KEYCODE_NUMPAD_9) {
            if(event.getAction()==KeyEvent.ACTION_UP)press(Integer.toString(code-KeyEvent.KEYCODE_NUMPAD_0));
            return true;
        }
        if (code == KeyEvent.KEYCODE_DEL) {
            if (event.getAction() == KeyEvent.ACTION_UP) deleteDigit();
            return true;
        }
        return false;
    }

    private void deleteDigit() {
        if (pin.length() == 0 || awaiting) return;
        pin.deleteCharAt(pin.length() - 1);
        for (int i = 0; i < slots.length; i++) slots[i].setText(i < pin.length() ? "●" : "");
    }

    private void updateFocus() {
        remote.setRow(selectedRow);
        for (int row = 0; row < rows.length; row++) {
            GradientDrawable outline = new GradientDrawable();
            outline.setColor(Color.TRANSPARENT);
            outline.setCornerRadius(dp(30));
            if (row == selectedRow) outline.setStroke(dp(2), 0xFF777777);
            rows[row].setBackground(outline);
            for (int col = 0; col < 3; col++) {
                int i = row == 3 ? 9 : row * 3 + col;
                if (i < buttons.length && buttons[i] != null) buttons[i].setTextColor(row == selectedRow ? Color.WHITE : 0xFF888888);
            }
        }
    }

    private static final class RemoteIllustration extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int row;
        RemoteIllustration(Context context) { super(context); }
        void setRow(int selectedRow) {
            if (row != selectedRow) { row = selectedRow; invalidate(); }
        }
        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), size = Math.min(w, h);
            float cx = w / 2f, cy = h / 2f, radius = size * .48f;
            paint.setColor(0xFFE8E9ED); paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy, radius, paint);
            paint.setColor(0xFFCCD0D5); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(size * .006f);
            canvas.drawCircle(cx, cy, radius * .36f, paint);
            paint.setStyle(Paint.Style.FILL); paint.setColor(0xFF171717);
            paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(size * .14f);
            Paint.FontMetrics fm = paint.getFontMetrics();
            float baseline = cy - (fm.ascent + fm.descent) / 2f;
            if (row < 3) {
                canvas.drawText(Integer.toString(row * 3 + 1), cx - radius * .68f, baseline, paint);
                canvas.drawText(Integer.toString(row * 3 + 2), cx, baseline, paint);
                canvas.drawText(Integer.toString(row * 3 + 3), cx + radius * .68f, baseline, paint);
            } else canvas.drawText("0", cx, baseline, paint);
            paint.setColor(0xFF666666); paint.setTextSize(size * .08f);
            canvas.drawText("▲", cx, cy - radius * .62f, paint);
            canvas.drawText("▼", cx, cy + radius * .78f, paint);
        }
    }

    private static final class SlotView extends TextView {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        SlotView(Context context, boolean first) {
            super(context);
            line.setColor(first ? 0xFFF0F0F0 : 0xFF444444);
            line.setStrokeWidth(getResources().getDisplayMetrics().density * 2);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.drawLine(0, getHeight() - line.getStrokeWidth(), getWidth(),
                    getHeight() - line.getStrokeWidth(), line);
        }
    }
}

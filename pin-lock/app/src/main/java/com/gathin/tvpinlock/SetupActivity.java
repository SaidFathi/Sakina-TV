package com.gathin.tvpinlock;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.widget.Toast;

public final class SetupActivity extends Activity {
    private static final int OLD = 0, NEW = 1, CONFIRM = 2;
    private PinPad pad;
    private int stage;
    private String first;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        stage = PinStore.exists(this) ? OLD : NEW;
        pad = new PinPad(this, stage == OLD ? "أدخل رقم PIN لإدارة القفل" : "أنشئ رقم PIN من ٤ خانات", this::submitted);
        setContentView(pad);
    }

    @Override protected void onActivityResult(int request,int result,android.content.Intent data){
        super.onActivityResult(request,result,data);
        if(request==VideoFilter.REQUEST)VideoFilter.accepted(this,result==RESULT_OK);
    }

    private void submitted(String pin) {
        pad.clear();
        if (stage == OLD) {
            if (!PinStore.verify(this, pin)) { pad.message("رقم غير صحيح"); return; }
            if(getIntent().getBooleanExtra("family",false)){Family.open(this);return;}
            new AlertDialog.Builder(this).setTitle("إدارة قفل التلفاز")
                    .setItems(new String[]{"تغيير رقم PIN", "إيقاف القفل"}, (dialog, which) -> {
                        if (which == 0) { stage = NEW; pad.title("أدخل رقم PIN جديداً"); }
                        else { VideoFilter.stop(this); Family.prefs(this).edit().clear().apply(); PinStore.clear(this); Toast.makeText(this, "أُوقف القفل", Toast.LENGTH_LONG).show(); finish(); }
                    }).setNegativeButton("إلغاء", (dialog, which) -> finish()).show();
        } else if (stage == NEW) {
            first = pin;
            stage = CONFIRM;
            pad.title("أعد إدخال الرقم للتأكيد");
        } else if (first.equals(pin)) {
            PinStore.set(this, pin);
            first = null;
            finish();
            PinLockService.lockNow();
        } else {
            first = null;
            stage = NEW;
            pad.title("الرقمان مختلفان؛ ابدأ من جديد");
        }
    }

    @Override public void onBackPressed() {
        // A partially entered PIN is never stored.
        first = null;
        super.onBackPressed();
    }
}

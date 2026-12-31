package com.github.thiagokokada.meowprinter.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.github.thiagokokada.meowprinter.ble.Cplm10SppSession;

/** Isolated hardware test screen: the original BLE printing flow remains intact. */
public final class Cplm10SppActivity extends AppCompatActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView status, log;
    private Button connect, disconnect, query, reference, orientation, doubleCopy;
    private String preferredAddress;
    private final Runnable refresh = new Runnable() {
        @Override public void run() { update(); handler.postDelayed(this, 350); }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        preferredAddress = getIntent().getStringExtra("printerAddress");
        ScrollView scroll = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(18 * getResources().getDisplayMetrics().density);
        panel.setPadding(pad,pad,pad,pad);
        scroll.addView(panel);
        setContentView(scroll);
        TextView heading = new TextView(this);
        heading.setText("CPLM10 · Classic Bluetooth prototype");
        heading.setTextSize(21);
        panel.addView(heading);
        TextView notes = new TextView(this);
        notes.setText("15 × 30 mm precut labels only. Pair printer in Android Settings. Close CorePrint before connecting. Start with paper partly exposed. Test one reference label before the orientation or two-copy test. Keep hands clear of rollers. A status response is not proof of mechanical success.");
        panel.addView(notes);
        status = new TextView(this);
        status.setTextSize(18);
        panel.addView(status);
        connect = button(panel, "Connect / reconnect SPP", () -> Cplm10SppSession.connect(this, preferredAddress));
        query = button(panel, "Read printer status", Cplm10SppSession::status);
        reference = button(panel, "Print 1 — captured Test 1 reference", () -> Cplm10SppSession.print(false,1));
        orientation = button(panel, "Print 1 — orientation markers", () -> Cplm10SppSession.print(true,1));
        doubleCopy = button(panel, "Print 2 — reference copies", () -> Cplm10SppSession.print(false,2));
        disconnect = button(panel, "Disconnect SPP", Cplm10SppSession::disconnect);
        button(panel, "Copy session log", () -> {
            ClipboardManager cm = getSystemService(ClipboardManager.class);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("CPLM10 log", Cplm10SppSession.logText()));
            Toast.makeText(this,"Session log copied",Toast.LENGTH_SHORT).show();
        });
        button(panel, "Back to MeowPrinter (keep connection)", this::finish);
        log = new TextView(this);
        log.setTextIsSelectable(true);
        log.setTextSize(12);
        panel.addView(log);
        update();
    }

    private Button button(LinearLayout panel, String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(v -> { action.run(); update(); });
        panel.addView(b);
        return b;
    }

    @Override protected void onStart() {
        super.onStart();
        handler.removeCallbacks(refresh);
        handler.post(refresh);
    }

    @Override protected void onStop() {
        handler.removeCallbacks(refresh);
        super.onStop();
        // SPP is process-scoped, not released on Activity stop.
    }

    private void update() {
        boolean busy = Cplm10SppSession.isBusy();
        boolean connected = Cplm10SppSession.isConnected();
        status.setText(busy ? "Working…" : connected ? "SPP connected" : "SPP disconnected");
        connect.setEnabled(!busy && !connected);
        disconnect.setEnabled(!busy && connected);
        query.setEnabled(!busy && connected);
        reference.setEnabled(!busy && connected);
        orientation.setEnabled(!busy && connected);
        doubleCopy.setEnabled(!busy && connected);
        String text = Cplm10SppSession.logText();
        if (!text.contentEquals(log.getText())) log.setText(text);
    }
}

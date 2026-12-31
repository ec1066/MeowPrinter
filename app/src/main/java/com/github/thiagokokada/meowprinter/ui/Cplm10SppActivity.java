package com.github.thiagokokada.meowprinter.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.widget.EditText;
import android.widget.ImageView;
import android.text.InputType;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import com.github.thiagokokada.meowprinter.print.Cplm10QrLabel;
import com.github.thiagokokada.meowprinter.print.Cplm10LabelRaster;
import com.github.thiagokokada.meowprinter.ble.Cplm10SppSession;

/** Isolated hardware test screen: the original BLE printing flow remains intact. */
public final class Cplm10SppActivity extends AppCompatActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView status, log;
    private Button connect, disconnect, query, reference, orientation, doubleCopy;
    private String preferredAddress;
    private EditText qrData, qrId, qrDetail;
    private TextView qrInfo;
    private ImageView qrPreview;
    private Button qrOne, qrTen, qrStop;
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
        TextView qrHeading = new TextView(this);
        qrHeading.setText("QR label testing — 30 × 15 mm");
        qrHeading.setTextSize(19);
        panel.addView(qrHeading);
        qrData = field(panel, "Exact QR payload (not changed by visible text)", "HTD-000123");
        qrId = field(panel, "Visible inventory ID (optional)", "HTD-000123");
        qrDetail = field(panel, "Visible price / detail (optional)", "");
        qrPreview = new ImageView(this);
        qrPreview.setAdjustViewBounds(true);
        qrPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        panel.addView(qrPreview, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,(int)(125*getResources().getDisplayMetrics().density)));
        qrInfo = new TextView(this);
        panel.addView(qrInfo);
        button(panel, "Preview QR label", () -> renderQr());
        qrOne = button(panel, "Print 1 — QR test label", () -> {
            Cplm10LabelRaster label = renderQr();
            if(label != null) Cplm10SppSession.printQr(label.rows(),1);
        });
        qrTen = button(panel, "Print 10 — controlled QR repeat test", () -> {
            Cplm10LabelRaster label = renderQr();
            if(label != null) new AlertDialog.Builder(this)
                    .setTitle("Print 10 identical QR labels?")
                    .setMessage("First verify a single label can scan. Load enough labels. Each job waits for the printer response. You can stop after the current label.")
                    .setNegativeButton("Cancel",null)
                    .setPositiveButton("Print 10",(dialog,which) -> {
                        Cplm10SppSession.printQr(label.rows(),10);
                        update();
                    }).show();
        });
        qrStop = button(panel,"Stop after current QR label",Cplm10SppSession::stopAfterCurrentLabel);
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
        renderQr();
        update();
    }

    private EditText field(LinearLayout panel,String label,String initial) {
        TextView title=new TextView(this);
        title.setText(label);
        panel.addView(title);
        EditText input=new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setText(initial);
        panel.addView(input);
        return input;
    }

    private Cplm10LabelRaster renderQr() {
        try {
            Cplm10LabelRaster label=Cplm10QrLabel.render(qrData.getText().toString(),
                    qrId.getText().toString(),qrDetail.getText().toString());
            Bitmap bitmap=Bitmap.createBitmap(label.landscapeArgb(),Cplm10LabelRaster.WIDTH,
                    Cplm10LabelRaster.HEIGHT,Bitmap.Config.ARGB_8888);
            BitmapDrawable drawable=new BitmapDrawable(getResources(),bitmap);
            drawable.setFilterBitmap(false);
            qrPreview.setImageDrawable(drawable);
            qrInfo.setText(label.modules+" × "+label.modules+" modules; "+label.moduleDots
                    +" dots/module; 4-module quiet zone. "
                    +(label.moduleDots==2?"Small modules: verify scan reliability.":"Verify printed scan."));
            return label;
        } catch(Exception e) {
            qrPreview.setImageDrawable(null);
            qrInfo.setText("Cannot render: "+e.getMessage());
            return null;
        }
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
        qrOne.setEnabled(!busy && connected);
        qrTen.setEnabled(!busy && connected);
        qrStop.setEnabled(busy && Cplm10SppSession.isQrBatchRunning());
        qrData.setEnabled(!busy);
        qrId.setEnabled(!busy);
        qrDetail.setEnabled(!busy);
        String text = Cplm10SppSession.logText();
        if (!text.contentEquals(log.getText())) log.setText(text);
    }
}

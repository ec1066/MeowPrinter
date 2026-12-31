package com.github.thiagokokada.meowprinter.ble;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.Context;

import com.github.thiagokokada.meowprinter.print.Cplm10Protocol;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Process-scoped test session; never holds an Activity reference. */
@SuppressLint("MissingPermission")
public final class Cplm10SppSession {
    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");
    private static final java.util.concurrent.ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor();
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    private static final AtomicBoolean QR_BATCH = new AtomicBoolean();
    private static final AtomicBoolean STOP_BATCH = new AtomicBoolean();
    private static final ArrayDeque<String> LOG = new ArrayDeque<>();
    private static volatile Link current;

    private Cplm10SppSession() {}

    private static final class Link {
        final BluetoothSocket socket;
        final ArrayBlockingQueue<byte[]> replies = new ArrayBlockingQueue<>(32);
        volatile boolean ready;
        Link(BluetoothSocket socket) { this.socket = socket; }
    }

    public static boolean ownsTransport() { return current != null || BUSY.get(); }
    public static boolean isConnected() {
        Link c = current;
        return c != null && c.ready && c.socket.isConnected();
    }
    public static boolean isBusy() { return BUSY.get(); }

    public static synchronized String logText() { return String.join("\n", LOG); }

    public static synchronized void log(String message) {
        if (LOG.size() >= 150) LOG.removeFirst();
        LOG.addLast(new java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.US)
                .format(new java.util.Date()) + "  " + message);
    }

    private interface Operation { void run() throws Exception; }

    private static void submit(Operation op) {
        if (!BUSY.compareAndSet(false, true)) {
            log("Busy; request ignored (not queued)."); return;
        }
        WORK.execute(() -> {
            try { op.run(); }
            catch (Exception e) {
                log("ERROR: " + e.getClass().getSimpleName() + ": " + e.getMessage());
                Link link = current;
                if (link != null) invalidate(link);
                log("Disconnected. Inspect paper before retrying; no automatic reprint.");
            } finally { BUSY.set(false); }
        });
    }

    public static void connect(Context context, String preferredAddress) {
        Context app = context.getApplicationContext();
        submit(() -> {
            if (isConnected()) { log("Reusing the existing SPP connection."); return; }
            BluetoothManager manager = app.getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null || !adapter.isEnabled()) throw new IOException("Bluetooth is off.");
            BluetoothDevice chosen = null;
            int count = 0;
            for (BluetoothDevice device : adapter.getBondedDevices()) {
                String name = device.getName();
                if (name == null || !name.startsWith("Label Printer")) continue;
                if (device.getAddress().equalsIgnoreCase(preferredAddress == null ? "" : preferredAddress)) {
                    chosen = device; count = 1; break;
                }
                chosen = device; count++;
            }
            if (chosen == null || count != 1)
                throw new IOException("Pair the CPLM10 in Android Settings; select it in MeowPrinter if more than one Label Printer is paired.");
            log("Connecting to " + chosen.getName() + " using secure RFCOMM/SPP.");
            adapter.cancelDiscovery();
            Link link = new Link(chosen.createRfcommSocketToServiceRecord(SPP));
            current = link;
            ScheduledFuture<?> timeout = TIMER.schedule(() -> invalidate(link), 15, TimeUnit.SECONDS);
            try { link.socket.connect(); } finally { timeout.cancel(false); }
            if (current != link) throw new IOException("Connection timed out.");
            Thread reader = new Thread(() -> readLoop(link), "CPLM10-SPP-RX");
            reader.setDaemon(true);
            reader.start();
            write(link, Cplm10Protocol.versionQuery());
            byte[] version = await(link, 0xa8, 7);
            log("Version response: " + Cplm10Protocol.hex(version));
            link.ready = true;
            log("SPP connected; connection survives leaving this screen while app process stays alive.");
        });
    }

    public static void disconnect() {
        submit(() -> {
            Link link = current;
            if (link != null) invalidate(link);
            log("Disconnected by user.");
        });
    }

    public static void status() {
        submit(() -> {
            Link link = requireLink();
            link.replies.clear();
            write(link, Cplm10Protocol.statusQuery());
            log("Status: " + Cplm10Protocol.hex(await(link, 0xa3, 7)));
        });
    }

    public static void print(boolean orientation, int copies) {
        if (copies < 1 || copies > 2) throw new IllegalArgumentException("1 or 2 copies only");
        submit(() -> {
            Link link = requireLink();
            link.replies.clear();
            write(link, Cplm10Protocol.statusQuery());
            byte[] pre = await(link, 0xa3, 7);
            log("Pre-print status: " + Cplm10Protocol.hex(pre));
            if (pre.length != 3 || pre[0] != 0)
                throw new IOException("Status differs from known CP-01 pre-print response; no label sent.");
            byte[] wire = Cplm10Protocol.wireJob(orientation
                    ? Cplm10Protocol.orientationRows() : Cplm10Protocol.referenceRows());
            for (int i = 0; i < copies; i++) {
                log("TX " + (orientation ? "orientation" : "reference") + " job " + (i+1)
                        + "/" + copies + ": " + wire.length + " bytes; 240 raw rows.");
                write(link, wire);
            }
            for (int i = 0; i < copies; i++) {
                byte[] response = await(link, 0xa3, 14);
                log("Post-print response " + (i+1) + ": " + Cplm10Protocol.hex(response));
                if (response.length != 3 || response[0] != 0)
                    throw new IOException("Status differs from successful reference; inspect paper.");
            }
            log("All requested status responses received. Verify physical labels and tear position.");
        });
    }

    public static boolean isQrBatchRunning() { return QR_BATCH.get(); }

    public static void stopAfterCurrentLabel() {
        if (QR_BATCH.get() && STOP_BATCH.compareAndSet(false, true))
            log("Stop requested. No additional labels will be sent after the current response.");
    }

    /** Each label is acknowledged before the next is sent, so a 10-copy test cannot flood the printer. */
    public static void printQr(byte[][] rows, int copies) {
        if (copies != 1 && copies != 10)
            throw new IllegalArgumentException("Choose 1 or 10 QR test labels.");
        byte[] wire = Cplm10Protocol.wireJob(rows);
        submit(() -> {
            STOP_BATCH.set(false);
            QR_BATCH.set(true);
            int sent = 0;
            int responses = 0;
            try {
                Link link = requireLink();
                link.replies.clear();
                write(link, Cplm10Protocol.statusQuery());
                byte[] pre = await(link, 0xa3, 7);
                log("QR pre-print status: " + Cplm10Protocol.hex(pre));
                if (pre.length != 3 || pre[0] != 0)
                    throw new IOException("Unexpected pre-print status; no QR label sent.");
                for (int i = 0; i < copies; i++) {
                    if (STOP_BATCH.get()) break;
                    log("TX QR job " + (i+1) + "/" + copies + ": " + wire.length + " bytes; 240 raw rows.");
                    // Count attempts before the write: a partial write may have reached the printer.
                    sent++;
                    write(link, wire);
                    byte[] response = await(link, 0xa3, 14);
                    log("QR post-print response " + (i+1) + ": " + Cplm10Protocol.hex(response));
                    if (response.length != 3 || response[0] != 0)
                        throw new IOException("Unexpected QR post-print status; inspect paper.");
                    responses++;
                }
            } finally {
                log("QR run: " + sent + "/" + copies + " attempted, " + responses
                        + " expected status responses. Verify physical labels and scan results.");
                QR_BATCH.set(false);
                STOP_BATCH.set(false);
            }
        });
    }

    private static Link requireLink() throws IOException {
        Link link = current;
        if (link == null || !link.ready || !link.socket.isConnected())
            throw new IOException("Connect to the paired CPLM10 first.");
        return link;
    }

    private static void write(Link link, byte[] bytes) throws IOException {
        if (current != link) throw new IOException("Connection closed.");
        ScheduledFuture<?> timeout = TIMER.schedule(() -> invalidate(link), 15, TimeUnit.SECONDS);
        try {
            link.socket.getOutputStream().write(bytes);
            link.socket.getOutputStream().flush();
        } finally { timeout.cancel(false); }
    }

    private static byte[] await(Link link, int opcode, int seconds) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        while (System.nanoTime() < until) {
            if (current != link) throw new IOException("Connection lost while waiting for status.");
            byte[] frame = link.replies.poll(200, TimeUnit.MILLISECONDS);
            if (frame != null && (frame[2] & 255) == opcode && frame[3] == 1)
                return Arrays.copyOfRange(frame, 6, frame.length-2);
        }
        throw new IOException("No response to opcode " + Integer.toHexString(opcode).toUpperCase(java.util.Locale.US));
    }

    private static synchronized void invalidate(Link link) {
        if (current == link) current = null;
        link.ready = false;
        try { link.socket.close(); } catch (IOException ignored) {}
    }

    private static void readLoop(Link link) {
        try {
            InputStream in = link.socket.getInputStream();
            while (current == link) {
                int b = in.read();
                if (b < 0) throw new EOFException();
                if (b != 0x51) continue;
                if (readByte(in) != 0x78) continue;
                int op = readByte(in), flag = readByte(in);
                int n = readByte(in) | (readByte(in) << 8);
                if (n > 256) throw new IOException("Unexpected response length " + n);
                byte[] data = new byte[n];
                for (int i = 0; i < n; i++) data[i] = (byte) readByte(in);
                int crc = readByte(in), end = readByte(in);
                if (end != 255 || crc != Cplm10Protocol.crc8(data)) {
                    log("Ignoring response with invalid CRC or terminator.");
                    continue;
                }
                byte[] frame = new byte[n+8];
                frame[0]=0x51; frame[1]=0x78; frame[2]=(byte)op; frame[3]=(byte)flag;
                frame[4]=(byte)n; frame[5]=(byte)(n>>8);
                System.arraycopy(data,0,frame,6,n);
                frame[n+6]=(byte)crc; frame[n+7]=(byte)end;
                log("RX " + Cplm10Protocol.hex(frame));
                if (!link.replies.offer(frame)) throw new IOException("Response queue overflow.");
            }
        } catch (Exception e) {
            if (current == link) log("Printer connection ended: " + e.getClass().getSimpleName());
        } finally { invalidate(link); }
    }

    private static int readByte(InputStream in) throws IOException {
        int b = in.read();
        if (b < 0) throw new EOFException();
        return b;
    }
}

package com.example.home_appliance_control;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Classic Bluetooth (SPP / RFCOMM) link to the HC-05 module.
 * Every message is one ASCII line ending in '\n' (see Bluetooth_Protocol.pdf).
 */
public class BluetoothManagerHelper {

    private static final String TAG = "BluetoothManagerHelper";
    // Standard Serial Port Profile (SPP) UUID used by the HC-05
    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    public interface BluetoothListener {
        void onConnectionStateChanged(boolean isConnected, String deviceName);
        void onMessageReceived(String message);
        void onError(String errorMessage);
    }

    private final BluetoothAdapter bluetoothAdapter;
    private final Handler mainHandler;
    // One writer thread keeps commands in the order they were sent
    private final ExecutorService writeExecutor = Executors.newSingleThreadExecutor();

    private BluetoothSocket socket;
    private OutputStream outputStream;
    private ConnectedThread connectedThread;
    private ConnectThread connectThread;
    private BluetoothListener listener;
    private volatile boolean isConnected = false;
    private String connectedDeviceName = "";

    public BluetoothManagerHelper(Context context) {
        BluetoothManager manager = context.getSystemService(BluetoothManager.class);
        bluetoothAdapter = manager != null ? manager.getAdapter() : null;
        mainHandler = new Handler(Looper.getMainLooper());
    }

    public void setListener(BluetoothListener listener) {
        this.listener = listener;
    }

    public boolean isBluetoothSupported() {
        return bluetoothAdapter != null;
    }

    public boolean isBluetoothEnabled() {
        return bluetoothAdapter != null && bluetoothAdapter.isEnabled();
    }

    @SuppressLint("MissingPermission")
    public Set<BluetoothDevice> getPairedDevices() {
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled()) {
            return Collections.emptySet();
        }
        return bluetoothAdapter.getBondedDevices();
    }

    public boolean isConnected() {
        return isConnected;
    }

    public synchronized void connect(BluetoothDevice device) {
        if (device == null) return;
        disconnectInternal();

        connectThread = new ConnectThread(device);
        connectThread.start();
    }

    public synchronized void disconnect() {
        boolean wasActive = isConnected || connectThread != null;
        disconnectInternal();
        if (wasActive) {
            notifyStateChanged(false, "");
        }
    }

    /** Releases resources; call from onDestroy. */
    public void shutdown() {
        disconnect();
        writeExecutor.shutdownNow();
    }

    private synchronized void disconnectInternal() {
        isConnected = false;
        connectedDeviceName = "";

        if (connectThread != null) {
            connectThread.cancel();
            connectThread = null;
        }
        if (connectedThread != null) {
            connectedThread.cancel();
            connectedThread = null;
        }
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException e) {
                Log.e(TAG, "Could not close socket", e);
            }
            socket = null;
        }
        outputStream = null;
    }

    /** Sends one protocol line; the '\n' terminator is added here. */
    public void sendCommand(String command) {
        final OutputStream out;
        synchronized (this) {
            out = outputStream;
        }
        if (!isConnected || out == null) {
            notifyError("Not connected to the board");
            return;
        }

        final String line = command.endsWith("\n") ? command : command + "\n";
        writeExecutor.execute(() -> {
            try {
                out.write(line.getBytes(StandardCharsets.US_ASCII));
                out.flush();
                Log.d(TAG, "Sent: " + line.trim());
            } catch (IOException e) {
                Log.e(TAG, "Failed to send: " + line.trim(), e);
                synchronized (BluetoothManagerHelper.this) {
                    if (outputStream != out) return;   // an older connection, ignore
                }
                notifyError("Connection lost");
                disconnect();
            }
        });
    }

    private void notifyStateChanged(boolean connected, String deviceName) {
        mainHandler.post(() -> {
            if (listener != null) {
                listener.onConnectionStateChanged(connected, deviceName);
            }
        });
    }

    private void notifyMessageReceived(String message) {
        mainHandler.post(() -> {
            if (listener != null) {
                listener.onMessageReceived(message);
            }
        });
    }

    private void notifyError(String errorMessage) {
        mainHandler.post(() -> {
            if (listener != null) {
                listener.onError(errorMessage);
            }
        });
    }

    @SuppressLint("MissingPermission")
    private class ConnectThread extends Thread {
        private final BluetoothDevice device;
        private volatile BluetoothSocket mmSocket;
        private volatile boolean cancelled = false;

        ConnectThread(BluetoothDevice device) {
            this.device = device;
        }

        @Override
        public void run() {
            String name = device.getName() != null ? device.getName() : device.getAddress();

            if (bluetoothAdapter != null) {
                try {
                    bluetoothAdapter.cancelDiscovery();
                } catch (SecurityException e) {
                    Log.w(TAG, "cancelDiscovery not permitted", e);
                }
            }

            BluetoothSocket connected = null;
            try {
                mmSocket = device.createRfcommSocketToServiceRecord(SPP_UUID);
                mmSocket.connect();
                connected = mmSocket;
            } catch (IOException connectException) {
                closeQuietly(mmSocket);
                if (cancelled) return;
                // Some phones need the RFCOMM channel 1 fallback to reach the HC-05
                Log.w(TAG, "Standard connect failed, trying channel 1 fallback", connectException);
                try {
                    mmSocket = (BluetoothSocket) device.getClass()
                            .getMethod("createRfcommSocket", int.class)
                            .invoke(device, 1);
                    if (mmSocket != null) {
                        mmSocket.connect();
                        connected = mmSocket;
                    }
                } catch (Exception fallbackException) {
                    Log.e(TAG, "Fallback connect failed", fallbackException);
                    closeQuietly(mmSocket);
                }
            }

            if (connected == null || cancelled) {
                closeQuietly(connected);
                synchronized (BluetoothManagerHelper.this) {
                    if (connectThread == this) connectThread = null;
                }
                if (!cancelled) {
                    notifyError("Failed to connect to " + name);
                    notifyStateChanged(false, "");
                }
                return;
            }

            synchronized (BluetoothManagerHelper.this) {
                if (connectThread != this) {          // cancelled meanwhile
                    closeQuietly(connected);
                    return;
                }
                connectThread = null;
                try {
                    outputStream = connected.getOutputStream();
                } catch (IOException e) {
                    Log.e(TAG, "Error getting output stream", e);
                    closeQuietly(connected);
                    notifyError("Failed to open the connection");
                    notifyStateChanged(false, "");
                    return;
                }
                socket = connected;
                isConnected = true;
                connectedDeviceName = name;

                connectedThread = new ConnectedThread(connected);
                connectedThread.start();
            }

            notifyStateChanged(true, name);
        }

        void cancel() {
            cancelled = true;
            closeQuietly(mmSocket);
        }
    }

    private class ConnectedThread extends Thread {
        private final BluetoothSocket socket;
        private volatile boolean isRunning = true;

        ConnectedThread(BluetoothSocket socket) {
            this.socket = socket;
        }

        @Override
        public void run() {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII))) {
                String line;
                // readLine() splits on '\n', '\r' or "\r\n"
                while (isRunning && (line = reader.readLine()) != null) {
                    line = line.trim();
                    if (!line.isEmpty()) {
                        Log.d(TAG, "Received: " + line);
                        notifyMessageReceived(line);
                    }
                }
            } catch (IOException e) {
                if (isRunning) {
                    Log.e(TAG, "Connection lost", e);
                    notifyError("Connection lost");
                }
            }

            // Only tear down if this thread still belongs to the active connection
            synchronized (BluetoothManagerHelper.this) {
                if (connectedThread != this) return;
            }
            disconnect();
        }

        void cancel() {
            isRunning = false;
            closeQuietly(socket);
        }
    }

    private static void closeQuietly(BluetoothSocket s) {
        if (s == null) return;
        try {
            s.close();
        } catch (IOException e) {
            Log.w(TAG, "close() failed", e);
        }
    }
}

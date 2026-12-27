package com.example.home_appliance_control;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends AppCompatActivity implements BluetoothManagerHelper.BluetoothListener {

    private static final String TAG = "MainActivity";

    private BluetoothManagerHelper bluetoothHelper;
    private BluetoothDevice selectedDevice;
    private AppStorage storage;

    // UI Views
    private View viewConnectionIndicator;
    private TextView tvConnectionStatus;
    private TextView tvSelectedDevice;
    private Button btnConnect;
    private Button btnSelectDevice;

    private TextView tvLampStatus;
    private MaterialSwitch switchLamp;

    private TextView tvPlugStatus;
    private MaterialSwitch switchPlug;

    private TextView tvTemperature;
    private TextView tvActiveLimit;
    private EditText etTempLimit;
    private Button btnSetLimit;

    private MaterialCardView cardAlarmAlert;
    private TextView tvAlarmDetails;

    private TextView tvDoorStatus;
    private TextView tvDoorLogEmpty;
    private Button btnClearDoorLogs;
    private DoorLogAdapter doorLogAdapter;

    private boolean isProgrammaticChange = false;
    private boolean alarmActive = false;
    private String lastTemperature = null;
    private int temperatureLimit;

    // Permission Launcher
    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean allGranted = true;
                for (Boolean granted : result.values()) {
                    if (!granted) {
                        allGranted = false;
                        break;
                    }
                }
                if (allGranted) {
                    showDeviceSelectionDialog();
                } else {
                    Toast.makeText(this, "Bluetooth permissions are required to connect to the HC-05 module", Toast.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        storage = new AppStorage(this);
        temperatureLimit = storage.loadLimit();

        initViews();
        initBluetooth();
        setupListeners();

        showLimit(temperatureLimit);
        etTempLimit.setText(String.valueOf(temperatureLimit));
        doorLogAdapter.setEvents(storage.loadDoorLog());
        updateDoorLogEmptyState();
        setControlsEnabled(false);
    }

    private void initViews() {
        viewConnectionIndicator = findViewById(R.id.viewConnectionIndicator);
        tvConnectionStatus = findViewById(R.id.tvConnectionStatus);
        tvSelectedDevice = findViewById(R.id.tvSelectedDevice);
        btnConnect = findViewById(R.id.btnConnect);
        btnSelectDevice = findViewById(R.id.btnSelectDevice);

        tvLampStatus = findViewById(R.id.tvLampStatus);
        switchLamp = findViewById(R.id.switchLamp);

        tvPlugStatus = findViewById(R.id.tvPlugStatus);
        switchPlug = findViewById(R.id.switchPlug);

        tvTemperature = findViewById(R.id.tvTemperature);
        tvActiveLimit = findViewById(R.id.tvActiveLimit);
        etTempLimit = findViewById(R.id.etTempLimit);
        btnSetLimit = findViewById(R.id.btnSetLimit);

        cardAlarmAlert = findViewById(R.id.cardAlarmAlert);
        tvAlarmDetails = findViewById(R.id.tvAlarmDetails);

        tvDoorStatus = findViewById(R.id.tvDoorStatus);
        tvDoorLogEmpty = findViewById(R.id.tvDoorLogEmpty);
        btnClearDoorLogs = findViewById(R.id.btnClearDoorLogs);

        RecyclerView rvDoorLogs = findViewById(R.id.rvDoorLogs);
        doorLogAdapter = new DoorLogAdapter();
        rvDoorLogs.setLayoutManager(new LinearLayoutManager(this));
        rvDoorLogs.setAdapter(doorLogAdapter);
    }

    private void initBluetooth() {
        bluetoothHelper = new BluetoothManagerHelper(this);
        bluetoothHelper.setListener(this);

        if (!bluetoothHelper.isBluetoothSupported()) {
            Toast.makeText(this, "Bluetooth is not supported on this device", Toast.LENGTH_LONG).show();
            btnConnect.setEnabled(false);
            btnSelectDevice.setEnabled(false);
        }
    }

    private void setupListeners() {
        btnSelectDevice.setOnClickListener(v -> checkPermissionsAndSelectDevice());

        btnConnect.setOnClickListener(v -> {
            if (bluetoothHelper.isConnected()) {
                bluetoothHelper.disconnect();
            } else if (selectedDevice == null) {
                Toast.makeText(this, "Please select a Bluetooth device first", Toast.LENGTH_SHORT).show();
                checkPermissionsAndSelectDevice();
            } else {
                tvConnectionStatus.setText("Status: Connecting...");
                btnConnect.setEnabled(false);
                bluetoothHelper.connect(selectedDevice);
            }
        });

        switchLamp.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isProgrammaticChange) return;
            bluetoothHelper.sendCommand(isChecked ? "LAMP:1" : "LAMP:0");
        });

        switchPlug.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isProgrammaticChange) return;
            bluetoothHelper.sendCommand(isChecked ? "PLUG:1" : "PLUG:0");
        });

        btnSetLimit.setOnClickListener(v -> {
            String limitStr = etTempLimit.getText() != null ? etTempLimit.getText().toString().trim() : "";
            if (TextUtils.isEmpty(limitStr)) {
                Toast.makeText(this, "Please enter a temperature limit", Toast.LENGTH_SHORT).show();
                return;
            }
            int limit;
            try {
                limit = Integer.parseInt(limitStr);
            } catch (NumberFormatException e) {
                Toast.makeText(this, "The limit must be a whole number", Toast.LENGTH_SHORT).show();
                return;
            }
            temperatureLimit = limit;
            storage.saveLimit(limit);
            bluetoothHelper.sendCommand("LIMIT:" + limit);
        });

        btnClearDoorLogs.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Clear door log")
                .setMessage("Delete all saved door events?")
                .setPositiveButton("Clear", (d, w) -> {
                    doorLogAdapter.clearEvents();
                    storage.saveDoorLog(doorLogAdapter.getEvents());
                    updateDoorLogEmptyState();
                })
                .setNegativeButton("Cancel", null)
                .show());
    }

    private void checkPermissionsAndSelectDevice() {
        // minSdk is 31, so the Android 12+ runtime Bluetooth permissions always apply
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(new String[]{
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN
            });
            return;
        }

        if (!bluetoothHelper.isBluetoothEnabled()) {
            try {
                startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
            } catch (SecurityException e) {
                Log.e(TAG, "Permission denied for ACTION_REQUEST_ENABLE", e);
            }
            Toast.makeText(this, "Please enable Bluetooth first", Toast.LENGTH_SHORT).show();
            return;
        }

        showDeviceSelectionDialog();
    }

    @SuppressLint("MissingPermission")
    private void showDeviceSelectionDialog() {
        Set<BluetoothDevice> pairedDevices = bluetoothHelper.getPairedDevices();
        if (pairedDevices == null || pairedDevices.isEmpty()) {
            Toast.makeText(this, "No paired Bluetooth devices found. Pair the HC-05 in system settings first (PIN 1234).", Toast.LENGTH_LONG).show();
            return;
        }

        List<BluetoothDevice> deviceList = new ArrayList<>(pairedDevices);
        String[] deviceNames = new String[deviceList.size()];
        int defaultHc05Index = -1;

        for (int i = 0; i < deviceList.size(); i++) {
            BluetoothDevice dev = deviceList.get(i);
            String name = dev.getName() != null ? dev.getName() : "Unknown";
            deviceNames[i] = name + "\n" + dev.getAddress();
            if (name.toUpperCase(java.util.Locale.ROOT).contains("HC-05")) {
                defaultHc05Index = i;
            }
        }

        new AlertDialog.Builder(this)
                .setTitle("Select HC-05 / Bluetooth Device")
                .setSingleChoiceItems(deviceNames, defaultHc05Index, (dialog, which) -> {
                    selectedDevice = deviceList.get(which);
                    String devName = selectedDevice.getName() != null ? selectedDevice.getName() : selectedDevice.getAddress();
                    tvSelectedDevice.setText("Selected: " + devName + " (" + selectedDevice.getAddress() + ")");
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------------------------------------------------------------------
    // Bluetooth callbacks (always on the main thread)
    // ---------------------------------------------------------------------

    @Override
    public void onConnectionStateChanged(boolean isConnected, String deviceName) {
        btnConnect.setEnabled(true);
        setControlsEnabled(isConnected);

        if (isConnected) {
            viewConnectionIndicator.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#22C55E")));
            tvConnectionStatus.setText("Status: Connected to " + deviceName);
            btnConnect.setText("Disconnect");
            Toast.makeText(this, "Connected to " + deviceName, Toast.LENGTH_SHORT).show();

            // Give the board the limit stored in the app, then read the current state
            bluetoothHelper.sendCommand("LIMIT:" + temperatureLimit);
            bluetoothHelper.sendCommand("STATUS?");
        } else {
            viewConnectionIndicator.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#EF4444")));
            tvConnectionStatus.setText("Status: Disconnected");
            btnConnect.setText("Connect");
            setAlarm(false);
        }
    }

    @Override
    public void onMessageReceived(String message) {
        if (TextUtils.isEmpty(message)) return;
        Log.d(TAG, "Received: " + message);

        if (message.startsWith("TEMP:")) {
            showTemperature(message.substring(5).trim());
        } else if (message.equals("DOOR:OPEN")) {
            showDoor(true);
            logDoorEvent(true);
        } else if (message.equals("DOOR:CLOSED")) {
            showDoor(false);
            logDoorEvent(false);
        } else if (message.equals("ALARM:1")) {
            setAlarm(true);
        } else if (message.equals("ALARM:0")) {
            setAlarm(false);
        } else if (message.startsWith("ACK:")) {
            handleAck(message.substring(4).trim());
        } else if (message.startsWith("STATUS:")) {
            handleStatus(message.substring(7).trim());
        }
    }

    @Override
    public void onError(String errorMessage) {
        Toast.makeText(this, errorMessage, Toast.LENGTH_SHORT).show();
    }

    // ---------------------------------------------------------------------
    // Protocol message handling
    // ---------------------------------------------------------------------

    private void handleAck(String command) {
        switch (command) {
            case "LAMP:1": showLamp(true); break;
            case "LAMP:0": showLamp(false); break;
            case "PLUG:1": showPlug(true); break;
            case "PLUG:0": showPlug(false); break;
            default:
                if (command.startsWith("LIMIT:")) {
                    try {
                        showLimit(Integer.parseInt(command.substring(6).trim()));
                    } catch (NumberFormatException ignored) {
                        // malformed ACK, ignore
                    }
                }
                break;
        }
    }

    /** STATUS:LAMP=1,PLUG=0,DOOR=CLOSED,TEMP=27.5,ALARM=0 */
    private void handleStatus(String body) {
        Map<String, String> fields = new HashMap<>();
        for (String part : body.split(",")) {
            int eq = part.indexOf('=');
            if (eq > 0) {
                fields.put(part.substring(0, eq).trim(), part.substring(eq + 1).trim());
            }
        }

        if (fields.containsKey("LAMP")) showLamp("1".equals(fields.get("LAMP")));
        if (fields.containsKey("PLUG")) showPlug("1".equals(fields.get("PLUG")));
        // The status reply is not a door change, so it is shown but not logged
        if (fields.containsKey("DOOR")) showDoor("OPEN".equals(fields.get("DOOR")));
        if (fields.containsKey("TEMP")) showTemperature(fields.get("TEMP"));
        if (fields.containsKey("ALARM")) setAlarm("1".equals(fields.get("ALARM")));
    }

    // ---------------------------------------------------------------------
    // UI updates
    // ---------------------------------------------------------------------

    private void setControlsEnabled(boolean enabled) {
        switchLamp.setEnabled(enabled);
        switchPlug.setEnabled(enabled);
        btnSetLimit.setEnabled(enabled);
    }

    private void showLamp(boolean isOn) {
        isProgrammaticChange = true;
        switchLamp.setChecked(isOn);
        isProgrammaticChange = false;
        tvLampStatus.setText(isOn ? "Status: ON (Relay Active)" : "Status: OFF");
        tvLampStatus.setTextColor(isOn ? Color.parseColor("#D97706") : Color.parseColor("#64748B"));
    }

    private void showPlug(boolean isOn) {
        isProgrammaticChange = true;
        switchPlug.setChecked(isOn);
        isProgrammaticChange = false;
        tvPlugStatus.setText(isOn ? "Status: ON (Powered)" : "Status: OFF (No Power)");
        tvPlugStatus.setTextColor(isOn ? Color.parseColor("#2563EB") : Color.parseColor("#64748B"));
    }

    private void showTemperature(String value) {
        try {
            Float.parseFloat(value);
        } catch (NumberFormatException e) {
            return;                                  // ignore a corrupted reading
        }
        lastTemperature = value;
        tvTemperature.setText(value + " °C");
        if (alarmActive) updateAlarmText();
    }

    private void showLimit(int limit) {
        tvActiveLimit.setText("Limit: " + limit + " °C");
    }

    private void showDoor(boolean isOpen) {
        tvDoorStatus.setText(isOpen ? "OPEN" : "CLOSED");
        if (isOpen) {
            tvDoorStatus.setTextColor(Color.parseColor("#991B1B"));
            tvDoorStatus.setBackgroundColor(Color.parseColor("#FEE2E2"));
        } else {
            tvDoorStatus.setTextColor(Color.parseColor("#166534"));
            tvDoorStatus.setBackgroundColor(Color.parseColor("#DCFCE7"));
        }
    }

    /** Every DOOR message is a change: stamp it with the phone's clock and save it. */
    private void logDoorEvent(boolean isOpen) {
        doorLogAdapter.addEvent(new DoorEvent(System.currentTimeMillis(), isOpen));
        storage.saveDoorLog(doorLogAdapter.getEvents());
        updateDoorLogEmptyState();
    }

    private void updateDoorLogEmptyState() {
        tvDoorLogEmpty.setVisibility(doorLogAdapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);
    }

    private void setAlarm(boolean active) {
        alarmActive = active;
        if (active) {
            cardAlarmAlert.setVisibility(View.VISIBLE);
            updateAlarmText();
            tvTemperature.setTextColor(Color.parseColor("#DC2626"));
        } else {
            cardAlarmAlert.setVisibility(View.GONE);
            tvTemperature.setTextColor(Color.parseColor("#0284C7"));
        }
    }

    private void updateAlarmText() {
        String temp = lastTemperature != null ? lastTemperature + " °C" : "The temperature";
        tvAlarmDetails.setText(temp + " is above the limit of " + temperatureLimit + " °C");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bluetoothHelper != null) {
            bluetoothHelper.setListener(null);
            bluetoothHelper.shutdown();
        }
    }
}

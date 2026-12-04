package com.example.rccar;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;

/**
 * 第一页：列出已配对的蓝牙设备，点「连接」进入控制页。
 *
 * 只显示已配对设备 —— HC-06 必须先配对才能连，所以不做搜索。
 */
public class MainActivity extends Activity {

    /** 经典蓝牙串口（SPP）的固定 UUID，HC-06 用这个 */
    private static final UUID SPP_UUID =
            UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private LinearLayout container;
    private TextView status;
    private BluetoothAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        container = findViewById(R.id.container);
        status = findViewById(R.id.status);

        if (Build.VERSION.SDK_INT >= 31
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 1);
            return;
        }
        initBluetooth();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == 1) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                initBluetooth();
            } else {
                status.setText("没有蓝牙权限，无法列出设备。\n请到系统设置里手动授予「附近的设备」权限。");
            }
        }
    }

    private void initBluetooth() {
        BluetoothManager bm = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
        adapter = bm == null ? null : bm.getAdapter();
        if (adapter == null) {
            status.setText("这台设备不支持蓝牙");
            return;
        }
        if (!adapter.isEnabled()) {
            status.setText("蓝牙没打开。\n请先打开蓝牙，再回到这个页面。");
            return;
        }
        showBondedDevices();
    }

    private void showBondedDevices() {
        container.removeAllViews();
        Set<BluetoothDevice> bonded;
        try {
            bonded = adapter.getBondedDevices();
        } catch (SecurityException e) {
            status.setText("没有权限读取设备列表");
            return;
        }
        if (bonded == null || bonded.isEmpty()) {
            status.setText("没有已配对的设备。\n请先到「设置 → 蓝牙」配对 HC-06（密码一般是 1234 或 0000），\n配对成功后再回来。");
            return;
        }
        status.setText("已配对 " + bonded.size() + " 台，点「连接」进入");
        for (BluetoothDevice device : bonded) {
            container.addView(buildRow(device));
        }
    }

    private View buildRow(BluetoothDevice device) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, 18, 0, 18);

        TextView name = new TextView(this);
        name.setText(safeName(device));
        name.setTextSize(16);
        row.addView(name, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        Button btn = new Button(this);
        btn.setText("连接");
        btn.setOnClickListener(v -> connect(device, btn));
        row.addView(btn);
        return row;
    }

    private void connect(BluetoothDevice device, Button btn) {
        btn.setEnabled(false);
        btn.setText("连接中…");
        status.setText("正在连接 " + safeName(device) + " …");
        final String devName = safeName(device);

        new Thread(() -> {
            BluetoothSocket socket = null;
            try {
                socket = device.createRfcommSocketToServiceRecord(SPP_UUID);
                socket.connect();
                BtLink.get().attach(socket, devName);
                runOnUiThread(() -> {
                    status.setText("已连接 " + devName);
                    startActivity(new Intent(MainActivity.this, ControlActivity.class));
                });
            } catch (Exception e) {
                try {
                    if (socket != null) {
                        socket.close();
                    }
                } catch (IOException ignored) {
                }
                String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                runOnUiThread(() -> {
                    btn.setEnabled(true);
                    btn.setText("重连");
                    status.setText("连接失败：" + msg + "\n\n排查：小车是否上电？模块指示灯是否在闪？是否已配对？");
                });
            }
        }).start();
    }

    private String safeName(BluetoothDevice d) {
        try {
            String n = d.getName();
            return n == null ? d.getAddress() : n;
        } catch (SecurityException e) {
            return d.getAddress();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adapter != null && adapter.isEnabled()) {
            showBondedDevices();
        }
    }
}

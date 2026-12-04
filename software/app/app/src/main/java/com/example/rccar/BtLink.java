package com.example.rccar;

import android.bluetooth.BluetoothSocket;

import java.io.IOException;
import java.io.OutputStream;

/**
 * 蓝牙连接的单例：整个 App 共用一条 socket。
 *
 * 发送的是 5 字节二进制帧：
 *   0xAA | CMD | SPEED | CHK | 0x55      CHK = 0xAA ^ CMD ^ SPEED
 */
public class BtLink {

    private static final BtLink INSTANCE = new BtLink();

    public static BtLink get() {
        return INSTANCE;
    }

    private BluetoothSocket socket;
    private OutputStream out;
    private String deviceName = "";

    private BtLink() {
    }

    public synchronized void attach(BluetoothSocket s, String name) throws IOException {
        socket = s;
        out = s.getOutputStream();
        deviceName = name == null ? "" : name;
    }

    public synchronized boolean isConnected() {
        return socket != null && socket.isConnected() && out != null;
    }

    public synchronized String deviceName() {
        return deviceName;
    }

    /** 组帧：AA CMD SPEED CHK 55 */
    public static byte[] buildFrame(int cmd, int speed) {
        int c = cmd & 0xFF;
        int s = speed & 0xFF;
        int chk = 0xAA ^ c ^ s;
        return new byte[]{(byte) 0xAA, (byte) c, (byte) s, (byte) chk, (byte) 0x55};
    }

    /** 发一帧。失败返回 false（通常是对方断开）。 */
    public synchronized boolean sendFrame(int cmd, int speed) {
        if (out == null) {
            return false;
        }
        try {
            out.write(buildFrame(cmd, speed));
            out.flush();
            return true;
        } catch (IOException e) {
            close();
            return false;
        }
    }

    /** 发停车帧 */
    public synchronized boolean sendStop() {
        return sendFrame(0x00, 0);
    }

    public synchronized void close() {
        try {
            if (out != null) {
                out.close();
            }
        } catch (IOException ignored) {
        }
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
        out = null;
        socket = null;
        deviceName = "";
    }
}

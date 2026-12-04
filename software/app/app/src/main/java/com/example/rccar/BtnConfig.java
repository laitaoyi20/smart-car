package com.example.rccar;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 按钮配置：每个按钮绑定一个「命令字」，按下发这个命令，松开再发一个命令（默认 0x00 停止）。
 *
 * 与 STM32 固件约定（见 蓝牙协议.md）：
 *   0x00 停止 / 0x01 前进 / 0x02 后退 / 0x03 左转 / 0x04 右转
 *   0x05 原地左旋 / 0x06 原地右旋
 */
public class BtnConfig {

    public static final String[] KEYS = {
            "forward", "backward", "left", "right", "spin_left", "spin_right", "stop"
    };
    public static final String[] NAMES = {
            "前进", "后退", "左转", "右转", "原地左旋", "原地右旋", "刹车"
    };
    /** 默认按下命令字 */
    public static final int[] DEFAULT_PRESS = {0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x00};
    /** 默认松开命令字（一律停车） */
    public static final int DEFAULT_RELEASE = 0x00;

    /** 换了新的键类型（int），用新的 prefs 文件，避免和旧版字符串冲突 */
    private static final String PREF = "btn_config_v2";
    private static final String KEY_SPEED = "speed";

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static int pressCmd(Context c, int index) {
        return sp(c).getInt(KEYS[index] + "_press", DEFAULT_PRESS[index]) & 0xFF;
    }

    public static int releaseCmd(Context c, int index) {
        return sp(c).getInt(KEYS[index] + "_release", DEFAULT_RELEASE) & 0xFF;
    }

    public static void set(Context c, int index, int press, int release) {
        sp(c).edit()
                .putInt(KEYS[index] + "_press", press & 0xFF)
                .putInt(KEYS[index] + "_release", release & 0xFF)
                .apply();
    }

    public static void resetAll(Context c) {
        sp(c).edit().clear().apply();
    }

    /** 默认速度 50（0~100） */
    public static int speed(Context c) {
        return sp(c).getInt(KEY_SPEED, 50);
    }

    public static void setSpeed(Context c, int speed) {
        if (speed < 0) {
            speed = 0;
        }
        if (speed > 100) {
            speed = 100;
        }
        sp(c).edit().putInt(KEY_SPEED, speed).apply();
    }

    /** 0x01 -> "01" */
    public static String hex(int cmd) {
        return String.format("%02X", cmd & 0xFF);
    }
}

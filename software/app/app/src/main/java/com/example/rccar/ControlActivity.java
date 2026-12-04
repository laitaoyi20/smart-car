package com.example.rccar;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/**
 * 第二页：遥控（强制横屏）。
 *
 * 交互要点：
 *   1. 速度用「高 / 中 / 低」三个按钮选择（100 / 75 / 50）
 *   2. 支持多指：按住前进时再按转弯，松手后回到前进；全部松开才停车
 *   3. 按住期间每 150ms 重发一帧，松开/切页面立即发停车帧
 */
public class ControlActivity extends Activity {

    private static final int REPEAT_MS = 150;
    /** 界面版本号，方便确认装的是哪一版 */
    private static final String VERSION = "v2.3";

    /** 三档速度：低 / 中 / 高 */
    private static final int[] PRESET_VALUES = {50, 75, 100};
    private static final int[] PRESET_BTN_IDS = {R.id.btnLow, R.id.btnMid, R.id.btnHigh};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable repeatTask;

    private TextView status;

    private int speed = 50;
    private int activeCmd = -1;

    /** 当前按住的按钮（0~6），后按的排在后面 */
    private final ArrayList<Integer> pressed = new ArrayList<>();

    private final int[] BUTTON_IDS = {
            R.id.btnForward, R.id.btnBackward, R.id.btnLeft, R.id.btnRight,
            R.id.btnSpinLeft, R.id.btnSpinRight, R.id.btnStop
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_control);

        status = findViewById(R.id.status);

        speed = BtnConfig.speed(this);
        if (!isPreset(speed)) {
            speed = PRESET_VALUES[0];
        }

        for (int i = 0; i < PRESET_BTN_IDS.length; i++) {
            bindSpeedButton(PRESET_BTN_IDS[i], i);
        }
        updateSpeedButtons();

        for (int i = 0; i < BUTTON_IDS.length; i++) {
            bind(BUTTON_IDS[i], i);
        }

        findViewById(R.id.btnEdit).setOnClickListener(v ->
                startActivity(new Intent(ControlActivity.this, EditActivity.class)));

        refreshStatus();
    }

    private boolean isPreset(int v) {
        for (int p : PRESET_VALUES) {
            if (p == v) {
                return true;
            }
        }
        return false;
    }

    /** 速度按钮：手指一按下就生效，不等抬手，避免与方向键抢事件 */
    private void bindSpeedButton(int viewId, final int presetIndex) {
        View v = findViewById(viewId);
        v.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.setPressed(true);
                    selectSpeed(presetIndex);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.setPressed(false);
                    return true;
                default:
                    return false;
            }
        });
    }

    private void selectSpeed(int presetIndex) {
        speed = PRESET_VALUES[presetIndex];
        BtnConfig.setSpeed(this, speed);
        updateSpeedButtons();
        refreshStatus();

        // 行进中换档：立刻用新速度补发一帧，不用等下一个 150ms
        if (activeCmd >= 0) {
            BtLink.get().sendFrame(activeCmd, speed);
        }
        Toast.makeText(this, "速度 " + speed, Toast.LENGTH_SHORT).show();
    }

    private void updateSpeedButtons() {
        for (int i = 0; i < PRESET_BTN_IDS.length; i++) {
            Button b = findViewById(PRESET_BTN_IDS[i]);
            boolean selected = PRESET_VALUES[i] == speed;
            b.setBackgroundTintList(ColorStateList.valueOf(
                    selected ? 0xFF2563EB : 0xFF334155));
            b.setTextColor(selected ? 0xFFFFFFFF : 0xFFCBD5E1);
            b.setAlpha(selected ? 1.0f : 0.75f);
        }
    }

    private void refreshStatus() {
        if (BtLink.get().isConnected()) {
            status.setText("已连接：" + BtLink.get().deviceName()
                    + "  ·  速度 " + speed + "  ·  " + VERSION);
            status.setTextColor(0xFF15803D);
        } else {
            status.setText("已断开  ·  " + VERSION);
            status.setTextColor(0xFFC0392B);
        }
    }

    private void bind(int viewId, final int index) {
        View view = findViewById(viewId);
        view.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setPressed(true);
                    onPress(index);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    onRelease(index);
                    return true;
                default:
                    return false;
            }
        });
    }

    private void onPress(int index) {
        pressed.remove(Integer.valueOf(index));
        pressed.add(index);

        activeCmd = BtnConfig.pressCmd(this, index);
        if (!BtLink.get().sendFrame(activeCmd, speed)) {
            activeCmd = -1;
            warnDisconnected();
            return;
        }
        startRepeat();
    }

    private void onRelease(int index) {
        pressed.remove(Integer.valueOf(index));

        if (pressed.isEmpty()) {
            // 全松开了：停车
            stopRepeat();
            activeCmd = -1;
            BtLink.get().sendFrame(BtnConfig.releaseCmd(this, index), 0);
            return;
        }

        // 还有别的手指按着：切回上一个仍按住的按钮（例如松转弯后回到前进）
        int last = pressed.get(pressed.size() - 1);
        activeCmd = BtnConfig.pressCmd(this, last);
        BtLink.get().sendFrame(activeCmd, speed);
        startRepeat();
    }

    private void startRepeat() {
        stopRepeat();
        repeatTask = new Runnable() {
            @Override
            public void run() {
                if (activeCmd < 0) {
                    return;
                }
                if (!BtLink.get().sendFrame(activeCmd, speed)) {
                    stopRepeat();
                    activeCmd = -1;
                    warnDisconnected();
                    return;
                }
                handler.postDelayed(this, REPEAT_MS);
            }
        };
        handler.postDelayed(repeatTask, REPEAT_MS);
    }

    private void stopRepeat() {
        if (repeatTask != null) {
            handler.removeCallbacks(repeatTask);
            repeatTask = null;
        }
    }

    private void warnDisconnected() {
        refreshStatus();
        Toast.makeText(this, "蓝牙已断开，小车会在 0.5 秒内自动停车", Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopRepeat();
        pressed.clear();
        activeCmd = -1;
        BtLink.get().sendStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        speed = BtnConfig.speed(this);
        if (!isPreset(speed)) {
            speed = PRESET_VALUES[0];
        }
        updateSpeedButtons();
        refreshStatus();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopRepeat();
    }
}

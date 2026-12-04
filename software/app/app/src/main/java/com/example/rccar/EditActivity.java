package com.example.rccar;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 第三页：编辑每个按钮的命令字（十六进制两位，如 01）。
 *
 * 命令字对照（固件约定）：
 *   00 停止 · 01 前进 · 02 后退 · 03 左转 · 04 右转 · 05 原地左旋 · 06 原地右旋
 */
public class EditActivity extends Activity {

    private LinearLayout rows;
    private final EditText[] pressFields = new EditText[BtnConfig.KEYS.length];
    private final EditText[] releaseFields = new EditText[BtnConfig.KEYS.length];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit);
        rows = findViewById(R.id.rows);

        buildRows();

        findViewById(R.id.btnSave).setOnClickListener(v -> save());
        findViewById(R.id.btnReset).setOnClickListener(v -> {
            BtnConfig.resetAll(this);
            buildRows();
            Toast.makeText(this, "已恢复默认命令字", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
    }

    private void buildRows() {
        rows.removeAllViews();

        TextView head = new TextView(this);
        head.setText("按钮              按下命令     松开命令");
        head.setTextSize(12);
        head.setPadding(0, 0, 0, 12);
        rows.addView(head);

        for (int i = 0; i < BtnConfig.KEYS.length; i++) {
            final int index = i;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, 10, 0, 10);

            TextView name = new TextView(this);
            name.setText(BtnConfig.NAMES[index] + "（默认 " + BtnConfig.hex(BtnConfig.DEFAULT_PRESS[index]) + "）");
            name.setTextSize(14);
            row.addView(name, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1));

            EditText press = makeField(BtnConfig.hex(BtnConfig.pressCmd(this, index)));
            pressFields[index] = press;
            row.addView(press);

            TextView gap = new TextView(this);
            gap.setText("  ");
            row.addView(gap);

            EditText release = makeField(BtnConfig.hex(BtnConfig.releaseCmd(this, index)));
            releaseFields[index] = release;
            row.addView(release);

            rows.addView(row);
        }
    }

    private EditText makeField(String value) {
        EditText et = new EditText(this);
        et.setText(value);
        et.setTextSize(15);
        et.setGravity(Gravity.CENTER);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        et.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});
        et.setWidth(150);
        return et;
    }

    /** 把 "1F" 这样的两位十六进制转成 0~255，失败返回 -1 */
    private int parseHex(String s) {
        if (s == null) {
            return -1;
        }
        s = s.trim().toUpperCase();
        if (s.length() == 1) {
            s = "0" + s;
        }
        if (s.length() != 2) {
            return -1;
        }
        try {
            return Integer.parseInt(s, 16);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void save() {
        int[] press = new int[BtnConfig.KEYS.length];
        int[] release = new int[BtnConfig.KEYS.length];

        for (int i = 0; i < BtnConfig.KEYS.length; i++) {
            int p = parseHex(pressFields[i].getText().toString());
            int r = parseHex(releaseFields[i].getText().toString());

            if (p < 0 || r < 0) {
                Toast.makeText(this,
                        BtnConfig.NAMES[i] + "：请输入两位十六进制，例如 01、0A、FF",
                        Toast.LENGTH_LONG).show();
                return;
            }
            press[i] = p;
            release[i] = r;
        }

        for (int i = 0; i < BtnConfig.KEYS.length; i++) {
            BtnConfig.set(this, i, press[i], release[i]);
        }
        Toast.makeText(this, "已保存，返回控制页生效", Toast.LENGTH_SHORT).show();
        finish();
    }
}

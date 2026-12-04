package com.endlessworld.watchaudio;

import android.app.Activity;
import android.os.Bundle;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 只是个说明页 —— 模块本身没有可配置项。
 *
 * 特意不依赖 androidx：模块 APK 只用来被 LSPosed 加载，装个 UI 框架纯属浪费体积。
 */
public final class SettingsActivity extends Activity {

    private static final String TEXT =
            "手表通话音频桥\n"
                    + "\n"
                    + "作用：让 OPPO 手表在通话中能切换手机的声音输出设备。\n"
                    + "\n"
                    + "启用步骤\n"
                    + "1. 在 LSPosed 里启用本模块；\n"
                    + "2. 作用域勾选「电话」(com.android.incallui) 与「OPPO 健康」(com.heytap.health)；\n"
                    + "3. 强制停止这两个应用，再重新打开 OPPO 健康；\n"
                    + "4. 手表上发起一次通话，通话界面里应能看到设备列表。\n"
                    + "\n"
                    + "排查\n"
                    + "日志过滤 WABridge 即可看到两侧的 hook 结果。\n"
                    + "小米侧读不到 CallAdapterUtils#onAudioStateChanged 说明版本不匹配；\n"
                    + "OPPO 侧读不到 sendCallAudioState 同理。\n";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(R.string.app_name);

        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 20, getResources().getDisplayMetrics());
        box.setPadding(pad, pad, pad, pad);
        scroll.addView(box);

        TextView tv = new TextView(this);
        tv.setText(TEXT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tv.setLineSpacing(0f, 1.25f);
        box.addView(tv);

        setContentView(scroll);
    }
}

package cn.daoer.attendanceassistant;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import cn.daoer.attendanceassistant.core.AuditLogStore;
import cn.daoer.attendanceassistant.ui.UiKit;

public class LogsActivity extends Activity {
    private AuditLogStore logs;
    private TextView latestView;
    private TextView logView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        logs = new AuditLogStore(this);

        LinearLayout body = UiKit.mountScreen(
                this,
                "运行记录",
                "测试、定时、权限和服务日志",
                true
        );

        body.addView(UiKit.sectionTitle(this, "最近状态"));
        LinearLayout latestCard = UiKit.card(this);
        latestView = UiKit.text(this, "暂无记录", 14, UiKit.TEXT_PRIMARY, true);
        latestCard.addView(latestView);
        body.addView(latestCard);

        Button refreshButton = UiKit.primaryButton(this, "刷新记录");
        refreshButton.setOnClickListener(v -> refreshLogs());
        body.addView(refreshButton);

        Button copyButton = UiKit.secondaryButton(this, "复制全部记录");
        copyButton.setOnClickListener(v -> copyLogs());
        body.addView(copyButton);

        Button clearButton = UiKit.secondaryButton(this, "清空记录");
        clearButton.setOnClickListener(v -> {
            logs.clear();
            refreshLogs();
            Toast.makeText(this, "记录已清空", Toast.LENGTH_SHORT).show();
        });
        body.addView(clearButton);

        body.addView(UiKit.sectionTitle(this, "完整日志"));
        LinearLayout logCard = UiKit.card(this);
        logView = UiKit.text(this, "", 12, UiKit.TEXT_PRIMARY, false);
        logView.setTextIsSelectable(true);
        logCard.addView(logView);
        body.addView(logCard);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshLogs();
    }

    private void refreshLogs() {
        String text = logs.read();
        int lineEnd = text.indexOf('\n');
        latestView.setText(lineEnd >= 0 ? text.substring(0, lineEnd) : text);
        logView.setText(text + "\n\n诊断文件：\n" + logs.getLogFilePath());
    }

    private void copyLogs() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) {
            Toast.makeText(this, "系统剪贴板不可用", Toast.LENGTH_SHORT).show();
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("attendance logs", logs.read()));
        Toast.makeText(this, "运行记录已复制", Toast.LENGTH_SHORT).show();
    }
}

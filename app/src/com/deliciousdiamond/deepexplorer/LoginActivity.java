package com.deliciousdiamond.deepexplorer;

import android.app.Activity;
import android.os.Build;
import android.graphics.Color;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Supabase email / phone OTP login page. */
public final class LoginActivity extends Activity {
    private EditText identifier, password, code;
    private TextView errorReason, errorLog;
    private String lastErrorLog = "";
    private TextView strength, verifySub;
    private Button continueButton, verifyButton;
    private LinearLayout loginPage, verifyPage, errorPage;
    private boolean isEmail;
    private String phoneIdentifier;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);
        identifier = findViewById(R.id.login_identifier);
        password = findViewById(R.id.login_password);
        strength = findViewById(R.id.login_strength);
        continueButton = findViewById(R.id.login_continue);
        loginPage = findViewById(R.id.login_page);
        verifyPage = findViewById(R.id.verify_page);
        verifySub = findViewById(R.id.verify_sub);
        errorPage = findViewById(R.id.error_page);
        errorReason = findViewById(R.id.error_reason);
        errorLog = findViewById(R.id.error_log);
        code = findViewById(R.id.verify_code);
        verifyButton = findViewById(R.id.verify_button);

        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { refreshState(); }
        };
        identifier.addTextChangedListener(watcher);
        password.addTextChangedListener(watcher);

        continueButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final String id = identifier.getText().toString().trim();
                final String pass = password.getText().toString();
                isEmail = true;
                phoneIdentifier = id;
                continueButton.setEnabled(false);
                continueButton.setText("发送中…");
                SupabaseClient.sendOtp(isEmail, phoneIdentifier, pass, new SupabaseClient.Callback() {
                    @Override public void ok(JSONObject body) {
                        continueButton.setText("继续");
                        refreshState();
                        verifySub.setText("一次性登录令牌已送达到您的邮箱。");
                        showVerify();
                    }
                    @Override public void fail(String message) {
                        continueButton.setText("继续");
                        refreshState();
                        showError("发送验证码", message);
                    }
                });
            }
        });

        findViewById(R.id.verify_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { showLogin(); }
        });

        verifyButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String token = code.getText().toString().trim();
                if (token.isEmpty()) {
                    Toast.makeText(LoginActivity.this, "请输入验证码", Toast.LENGTH_SHORT).show();
                    return;
                }
                verifyButton.setEnabled(false);
                verifyButton.setText("验证中…");
                SupabaseClient.verify(LoginActivity.this, isEmail, phoneIdentifier, token,
                        new SupabaseClient.Callback() {
                            @Override public void ok(JSONObject body) {
                                setResult(RESULT_OK);
                                finish();
                            }
                            @Override public void fail(String message) {
                                verifyButton.setEnabled(true);
                                verifyButton.setText("验证并登录");
                                showError("验证验证码", message);
                            }
                        });
            }
        });
        findViewById(R.id.error_retry).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                password.setText("");
                code.setText("");
                showLogin();
            }
        });
        findViewById(R.id.error_issue).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openIssue(); }
        });
        findViewById(R.id.error_back).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                code.setText("");
                showLogin();
            }
        });
        refreshState();
    }

    private void showError(String stage, String message) {
        String reason = message == null || message.trim().isEmpty() ? "未知错误" : message.trim();
        lastErrorLog = buildLog(stage, reason);
        try (FileOutputStream out = openFileOutput("login_error.log", MODE_PRIVATE)) {
            out.write(lastErrorLog.getBytes("UTF-8"));
        } catch (Throwable ignored) {
        }
        errorReason.setText("原因：" + reason);
        errorLog.setText(lastErrorLog);
        loginPage.animate().alpha(0f).setDuration(150).start();
        verifyPage.animate().alpha(0f).setDuration(150).start();
        errorPage.setVisibility(View.VISIBLE);
        errorPage.setAlpha(0f);
        errorPage.setTranslationX(dp(40));
        errorPage.animate().alpha(1f).translationX(0f).setDuration(260).start();
    }

    private String buildLog(String stage, String reason) {
        String version = "5.6.0";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
        }
        String id = identifier.getText().toString().trim();
        String masked = id;
        int at = id.indexOf('@');
        if (at > 1) masked = id.substring(0, 2) + "***" + id.substring(at);
        else if (id.length() > 2) masked = id.substring(0, 2) + "***";
        return "深探登录错误日志\n"
                + "时间：" + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()) + "\n"
                + "App 版本：" + version + "\n"
                + "设备：" + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                + "系统：Android " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")\n"
                + "登录方式：邮箱验证码\n"
                + "账号：" + masked + "\n"
                + "阶段：" + stage + "\n"
                + "接口：" + (stage.contains("发送") ? "/auth/v1/otp" : "/auth/v1/verify") + "\n"
                + "原因：" + reason + "\n"
                + "日志文件：login_error.log\n";
    }

    private void openIssue() {
        try {
            String title = "登录失败：" + (lastErrorLog.contains("原因：")
                    ? lastErrorLog.substring(lastErrorLog.indexOf("原因：") + 3, Math.min(lastErrorLog.length(), lastErrorLog.indexOf("原因：") + 60)).trim()
                    : "登录失败");
            Uri uri = Uri.parse("https://github.com/Deliciousdiamond/deepexplorer-delicious/issues/new?title="
                    + Uri.encode(title) + "&body=" + Uri.encode(lastErrorLog
                    + "\n\n---\n由 App 内登录错误页面生成"));
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (Throwable t) {
            Toast.makeText(this, "无法打开 GitHub", Toast.LENGTH_SHORT).show();
        }
    }

    private void refreshState() {
        String id = identifier.getText().toString().trim();
        String pass = password.getText().toString();
        boolean ready = !id.isEmpty() && !pass.isEmpty();
        continueButton.setEnabled(ready);
        continueButton.setBackgroundResource(ready ? R.drawable.bg_button_primary : R.drawable.bg_button_disabled);
        continueButton.setTextColor(getResources().getColor(ready ? R.color.on_primary : R.color.on_surface_variant));
        continueButton.setAlpha(1f);
        int score = 0;
        if (pass.length() >= 6) score++;
        if (pass.length() >= 10) score++;
        if (pass.matches(".*[A-Za-z].*") && pass.matches(".*[0-9].*")) score++;
        if (pass.matches(".*[^A-Za-z0-9].*")) score++;
        if (pass.isEmpty()) {
            strength.setText("密码安全度：--");
            strength.setTextColor(0xFF888888);
        } else if (score <= 1) {
            strength.setText("密码安全度：弱");
            strength.setTextColor(0xFFD93025);
        } else if (score <= 2) {
            strength.setText("密码安全度：中");
            strength.setTextColor(0xFFB06000);
        } else {
            strength.setText("密码安全度：强");
            strength.setTextColor(0xFF188038);
        }
    }

    private void showVerify() {
        errorPage.setVisibility(View.GONE);
        verifyPage.setVisibility(View.VISIBLE);
        verifyPage.setAlpha(0f);
        verifyPage.setTranslationX(dp(40));
        loginPage.animate().alpha(0f).translationX(-dp(40)).setDuration(220).start();
        verifyPage.animate().alpha(1f).translationX(0f).setDuration(260).start();
        code.requestFocus();
    }

    private void showLogin() {
        errorPage.setVisibility(View.GONE);
        loginPage.setVisibility(View.VISIBLE);
        loginPage.animate().alpha(1f).translationX(0f).setDuration(240).start();
        verifyPage.animate().alpha(0f).translationX(dp(40)).setDuration(200).start();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

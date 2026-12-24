package com.deliciousdiamond.deepexplorer;

import android.app.Activity;
import android.graphics.Color;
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

/** Supabase email / phone OTP login page. */
public final class LoginActivity extends Activity {
    private EditText identifier, password, code;
    private TextView successTitle, successCheck;
    private TextView strength, verifySub;
    private Button continueButton, verifyButton;
    private LinearLayout loginPage, verifyPage, successPage;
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
        successPage = findViewById(R.id.success_page);
        successTitle = findViewById(R.id.success_title);
        successCheck = findViewById(R.id.success_check);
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
                        Toast.makeText(LoginActivity.this, message, Toast.LENGTH_LONG).show();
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
                                showSuccess();
                            }
                            @Override public void fail(String message) {
                                verifyButton.setEnabled(true);
                                verifyButton.setText("验证并登录");
                                Toast.makeText(LoginActivity.this, message, Toast.LENGTH_LONG).show();
                            }
                        });
            }
        });
        refreshState();
    }

    private void showSuccess() {
        successTitle.setText("成功登录，\n欢迎您，" + AccountProfile.nickname(LoginActivity.this) + "。");
        verifyPage.animate().alpha(0f).translationX(-dp(40)).setDuration(180).start();
        successPage.setVisibility(View.VISIBLE);
        successPage.setAlpha(0f);
        successCheck.setScaleX(0f);
        successCheck.setScaleY(0f);
        successPage.animate().alpha(1f).setDuration(240).start();
        successCheck.animate().scaleX(1f).scaleY(1f).setStartDelay(140).setDuration(420)
                .setInterpolator(new android.view.animation.OvershootInterpolator()).start();
        successPage.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        successPage.postDelayed(new Runnable() {
            @Override public void run() { finish(); }
        }, 2800);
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
        verifyPage.setVisibility(View.VISIBLE);
        verifyPage.setAlpha(0f);
        verifyPage.setTranslationX(dp(40));
        loginPage.animate().alpha(0f).translationX(-dp(40)).setDuration(220).start();
        verifyPage.animate().alpha(1f).translationX(0f).setDuration(260).start();
        code.requestFocus();
    }

    private void showLogin() {
        loginPage.setVisibility(View.VISIBLE);
        loginPage.animate().alpha(1f).translationX(0f).setDuration(240).start();
        verifyPage.animate().alpha(0f).translationX(dp(40)).setDuration(200).start();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

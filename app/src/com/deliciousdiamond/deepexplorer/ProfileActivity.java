package com.deliciousdiamond.deepexplorer;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Full-screen account personalization page. */
public final class ProfileActivity extends Activity {
    private static final int REQ_AVATAR = 71;
    private ImageView image;
    private TextView emojiView;
    private EditText nickname;
    private boolean useImage;
    private String selectedAvatar;
    private int selectedColor;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);
        image = findViewById(R.id.profile_avatar_image);
        image.setClipToOutline(true);
        emojiView = findViewById(R.id.profile_avatar_emoji);
        nickname = findViewById(R.id.profile_nickname);
        selectedAvatar = AccountProfile.avatar(this);
        selectedColor = AccountProfile.colorIndex(this);
        useImage = AccountProfile.hasCustomImage(this);
        nickname.setText(AccountProfile.nickname(this));
        ((TextView) findViewById(R.id.profile_identifier)).setText(
                "账号：" + AccountStore.identifier(this));

        findViewById(R.id.profile_back).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        findViewById(R.id.profile_pick_image).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.setType("image/*");
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(Intent.createChooser(intent, "选择头像"), REQ_AVATAR);
            }
        });
        findViewById(R.id.profile_use_emoji).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                useImage = false;
                AccountProfile.setUseEmoji(ProfileActivity.this);
                refreshPreview();
            }
        });
        findViewById(R.id.profile_save).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!useImage) AccountProfile.setUseEmoji(ProfileActivity.this);
                AccountProfile.save(ProfileActivity.this, nickname.getText().toString(),
                        selectedAvatar, selectedColor);
                SupabaseClient.syncIfLoggedIn(ProfileActivity.this);
                Toast.makeText(ProfileActivity.this, "已保存", Toast.LENGTH_SHORT).show();
                finish();
            }
        });
        findViewById(R.id.profile_logout).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AccountStore.clear(ProfileActivity.this);
                Toast.makeText(ProfileActivity.this, "已退出登录", Toast.LENGTH_SHORT).show();
                finish();
            }
        });

        GridLayout grid = findViewById(R.id.profile_avatar_grid);
        for (int i = 0; i < AccountProfile.AVATARS.length; i++) {
            final String value = AccountProfile.AVATARS[i];
            Button b = new Button(this);
            b.setText(value);
            b.setTextSize(22);
            b.setAllCaps(false);
            b.setMinWidth(0);
            b.setMinHeight(0);
            b.setPadding(0, 0, 0, 0);
            b.setBackgroundResource(R.drawable.bg_icon_ripple);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.height = dp(52);
            lp.columnSpec = GridLayout.spec(i % 4, 1f);
            lp.rowSpec = GridLayout.spec(i / 4);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selectedAvatar = value;
                    useImage = false;
                    AccountProfile.setUseEmoji(ProfileActivity.this);
                    refreshPreview();
                }
            });
            grid.addView(b, lp);
        }
        LinearLayout colors = findViewById(R.id.profile_color_row);
        for (int i = 0; i < AccountProfile.COLORS.length; i++) {
            final int index = i;
            View dot = new View(this);
            dot.setBackgroundResource(R.drawable.bg_avatar_circle);
            dot.setBackgroundTintList(android.content.res.ColorStateList.valueOf(AccountProfile.COLORS[i]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(32), dp(32));
            lp.setMargins(dp(4), 0, dp(4), 0);
            dot.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selectedColor = index;
                    refreshPreview();
                }
            });
            colors.addView(dot, lp);
        }
        refreshPreview();
    }

    private void refreshPreview() {
        if (useImage) {
            Bitmap bitmap = AccountProfile.loadImage(this);
            if (bitmap != null) {
                image.setImageBitmap(bitmap);
                image.setVisibility(View.VISIBLE);
                emojiView.setVisibility(View.GONE);
                return;
            }
            useImage = false;
        }
        image.setVisibility(View.GONE);
        emojiView.setVisibility(View.VISIBLE);
        emojiView.setText(selectedAvatar);
        emojiView.setBackgroundTintList(android.content.res.ColorStateList.valueOf(AccountProfile.COLORS[selectedColor]));
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_AVATAR && resultCode == RESULT_OK && data != null) {
            if (AccountProfile.setCustomImage(this, data.getData())) {
                useImage = true;
                refreshPreview();
                Toast.makeText(this, "已选择本机头像", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "图片读取失败", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

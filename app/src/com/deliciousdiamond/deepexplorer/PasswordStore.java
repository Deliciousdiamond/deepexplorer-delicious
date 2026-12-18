package com.deliciousdiamond.deepexplorer;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Stores saved website passwords encrypted with an Android Keystore AES key. */
final class PasswordStore {
    private static final String FILE = "deepexplorer_passwords";
    private static final String KEY_ALIAS = "deepexplorer_password_key";

    private PasswordStore() {
    }

    static boolean has(Context context, String host) {
        return get(context, host) != null;
    }

    static String[] get(Context context, String host) {
        if (host == null || host.isEmpty()) return null;
        SharedPreferences prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        String encrypted = prefs.getString(host + ":p", null);
        if (encrypted == null) return null;
        try {
            String password = decrypt(encrypted);
            String user = prefs.getString(host + ":u", "");
            return new String[]{user == null ? "" : user, password};
        } catch (Throwable ignored) {
            return null;
        }
    }

    static boolean save(Context context, String host, String user, String password) {
        if (host == null || host.isEmpty() || password == null || password.isEmpty()) return false;
        try {
            String encrypted = encrypt(password);
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
                    .putString(host + ":u", user == null ? "" : user)
                    .putString(host + ":p", encrypted)
                    .apply();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static SecretKey key() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (!store.containsAlias(KEY_ALIAS)) {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build());
            generator.generateKey();
        }
        return (SecretKey) store.getKey(KEY_ALIAS, null);
    }

    private static String encrypt(String plain) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key());
        byte[] iv = cipher.getIV();
        byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":"
                + Base64.encodeToString(encrypted, Base64.NO_WRAP);
    }

    private static String decrypt(String value) throws Exception {
        String[] parts = value.split(":", 2);
        if (parts.length != 2) throw new IllegalArgumentException("bad value");
        byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP);
        byte[] encrypted = Base64.decode(parts[1], Base64.NO_WRAP);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
    }
}

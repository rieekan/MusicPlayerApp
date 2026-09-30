package com.example.musicapp;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKeys;

// Who is signed in to MusicAdmin on this phone (1.13.0). The device token from
// api/app/login is sent as "Authorization: Bearer <token>" on every MusicAdmin call
// (SyncClient, MainActivity2's update check), so the server knows which User each call is.
// Stored in EncryptedSharedPreferences - private to this app and encrypted at rest.
public final class AppSession {
    private static final String PREFS_NAME = "musicadmin_session";
    private static final String KEY_TOKEN = "token";
    private static final String KEY_USER_NAME = "userName";

    private AppSession() {}

    private static SharedPreferences prefs(Context context) {
        Context app = context.getApplicationContext();
        try {
            return EncryptedSharedPreferences.create(
                    PREFS_NAME,
                    MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC),
                    app,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
        } catch (Exception e) {
            // A broken Android Keystore shouldn't lock the User out of the app entirely -
            // fall back to ordinary app-private preferences.
            return app.getSharedPreferences(PREFS_NAME + "_plain", Context.MODE_PRIVATE);
        }
    }

    public static boolean isSignedIn(Context context) {
        return getToken(context) != null;
    }

    public static String getToken(Context context) {
        return prefs(context).getString(KEY_TOKEN, null);
    }

    public static String getUserName(Context context) {
        return prefs(context).getString(KEY_USER_NAME, null);
    }

    public static void save(Context context, String token, String userName) {
        prefs(context).edit().putString(KEY_TOKEN, token).putString(KEY_USER_NAME, userName).apply();
    }

    public static void clear(Context context) {
        prefs(context).edit().clear().apply();
    }

    public static String bearerHeader(Context context) {
        String token = getToken(context);
        return token == null ? "" : "Bearer " + token;
    }
}

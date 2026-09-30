package com.example.musicapp;

import androidx.appcompat.app.AppCompatActivity;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import org.json.JSONException;

import java.io.IOException;

// Signs this phone in to MusicAdmin with the User's own username and password (1.13.0).
// MainActivity2 sends the User here whenever AppSession has no device token - first run,
// after Sign out, or after the token is revoked on the admin Users page.
public class LoginActivity extends AppCompatActivity {
    private EditText editUserName;
    private EditText editPassword;
    private TextView txtLoginError;
    private Button btnSignIn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);
        getSupportActionBar().setTitle("Music App");

        editUserName = findViewById(R.id.editUserName);
        editPassword = findViewById(R.id.editPassword);
        txtLoginError = findViewById(R.id.txtLoginError);
        btnSignIn = findViewById(R.id.btnSignIn);

        String lastUser = getIntent().getStringExtra("userName");
        if (lastUser != null) editUserName.setText(lastUser);

        btnSignIn.setOnClickListener(v -> signIn());
        editPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                signIn();
                return true;
            }
            return false;
        });
    }

    private void signIn() {
        String userName = editUserName.getText().toString().trim();
        String password = editPassword.getText().toString();
        if (userName.isEmpty() || password.isEmpty()) {
            showError("Username and password are both required.");
            return;
        }

        btnSignIn.setEnabled(false);
        btnSignIn.setText("Signing in...");
        txtLoginError.setVisibility(View.GONE);

        String deviceName = Build.MANUFACTURER + " " + Build.MODEL + " - Music Player " + versionName();
        new Thread(() -> {
            try {
                String[] result = SyncClient.login(userName, password, deviceName);
                AppSession.save(this, result[0], result[1]);
                runOnUiThread(() -> {
                    startActivity(new Intent(this, MainActivity2.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                    finish();
                });
            } catch (SignedOutException e) {
                runOnUiThread(() -> showError(e.getMessage()));
            } catch (IOException | JSONException e) {
                runOnUiThread(() -> showError("Couldn't reach MusicAdmin. Check your connection and try again."));
            }
        }).start();
    }

    private void showError(String message) {
        txtLoginError.setText(message);
        txtLoginError.setVisibility(View.VISIBLE);
        btnSignIn.setEnabled(true);
        btnSignIn.setText("Sign in");
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }
}

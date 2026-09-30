package com.example.musicapp;

import java.io.IOException;

// MusicAdmin answered 401: this phone's device token is missing or was revoked (Sign out,
// or the admin Users page's Revoke). The caller clears AppSession and shows LoginActivity.
public class SignedOutException extends IOException {
    public SignedOutException(String message) {
        super(message);
    }
}

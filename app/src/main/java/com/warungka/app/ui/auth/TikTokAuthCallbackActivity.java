package com.warungka.app.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.warungka.app.ui.main.SellerModeActivity;
import com.warungka.app.utils.TikTokAuthManager;

/**
 * Receives the TikTok Login Kit https redirect (see TIKTOK_REDIRECT_URI),
 * exchanges the PKCE code for tokens,
 * and returns to SellerModeActivity.
 */
public class TikTokAuthCallbackActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handleCallback(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleCallback(intent);
    }

    private void handleCallback(Intent intent) {
        TikTokAuthManager manager = new TikTokAuthManager(this);
        manager.handleAuthIntent(this, intent, new TikTokAuthManager.AuthCallback() {
            @Override
            public void onSuccess(String displayName, String avatarUrl) {
                Toast.makeText(TikTokAuthCallbackActivity.this,
                        "TikTok terhubung: " + displayName, Toast.LENGTH_SHORT).show();
                Intent next = new Intent(TikTokAuthCallbackActivity.this, SellerModeActivity.class);
                next.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(next);
                finish();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(TikTokAuthCallbackActivity.this, message, Toast.LENGTH_LONG).show();
                finish();
            }
        });
    }
}

package com.brouken.player;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

public final class ShareLinkActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final Intent shared = getIntent();
        if (Intent.ACTION_SEND.equals(shared.getAction()) && "text/plain".equals(shared.getType())) {
            final Intent play = new Intent(Intent.ACTION_SEND).setClass(this, PlayerActivity.class)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, shared.getCharSequenceExtra(Intent.EXTRA_TEXT))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(play);
        }
        finish();
    }
}

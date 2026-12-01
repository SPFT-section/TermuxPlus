package com.termux.plus;

import android.app.Activity;
import android.content.Context;

/** Base activity for the TermuxPlus screens. Applies the in-app language override. */
public class PlusBaseActivity extends Activity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(PlusLocale.wrap(newBase));
    }
}

package com.termux.plus;

import android.app.Activity;
import android.content.Context;
import android.widget.Toast;

/** Base activity for the TermuxPlus screens. Applies the in-app language override. */
public class PlusBaseActivity extends Activity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(PlusLocale.wrap(newBase));
    }

    /** Pick the Thai or English string depending on the in-app language. */
    protected String tr(String th, String en) {
        return PlusLocale.isThai(this) ? th : en;
    }

    /** Run a shell script in a visible terminal session that stays open so the output can be read. */
    protected void launchInTerminal(String script, String label) {
        if (!PlusSetup.isBootstrapInstalled()) {
            Toast.makeText(this, tr("ติดตั้ง Termux ก่อนโดยเปิด Terminal หนึ่งครั้ง",
                "Open Terminal once to finish the bootstrap install first"), Toast.LENGTH_LONG).show();
            return;
        }
        try {
            PlusSetup.runInTerminalSession(this, script, label);
        } catch (Exception e) {
            Toast.makeText(this, tr("เปิดเทอร์มินัลไม่สำเร็จ: ", "Could not open the terminal: ") + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }
}

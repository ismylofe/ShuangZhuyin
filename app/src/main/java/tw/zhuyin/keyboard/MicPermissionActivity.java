package tw.zhuyin.keyboard;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

/**
 * A keyboard can't show the permission dialog itself, so 🎤 opens this invisible screen
 * once to ask for the microphone. When allowed, listening starts as soon as the
 * keyboard is back.
 */
public class MicPermissionActivity extends Activity {

    private static final int REQ = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT < 23 || VoiceInput.hasPermission(this)) {
            done(true);
            return;
        }
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        boolean ok = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (!ok) {
            Toast.makeText(this, "沒有麥克風權限,🎤 會改用 Google 語音視窗(部分 App 可能打不進去)",
                    Toast.LENGTH_LONG).show();
        }
        done(ok);
    }

    private void done(boolean granted) {
        ZhuyinIME.onMicPermission(granted);
        finish();
        overridePendingTransition(0, 0);
    }
}

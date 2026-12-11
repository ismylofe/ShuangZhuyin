package tw.zhuyin.keyboard;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognizerIntent;

import java.util.ArrayList;

/**
 * Invisible helper started by the keyboard's 🎤 key. It opens the phone's speech
 * recognizer (Google), hands the text back to the keyboard and closes, so the user
 * never has to switch input methods. Needs no microphone or network permission:
 * the recognizer app does the listening.
 */
public class VoiceActivity extends Activity {
    static final String EXTRA_LANG = "lang";
    private static final int REQ = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) return; // recreated while the recognizer is showing
        Intent i = recognizeIntent(getIntent().getStringExtra(EXTRA_LANG));
        try {
            startActivityForResult(i, REQ);
        } catch (ActivityNotFoundException e) {
            ZhuyinIME.onVoiceResult(null);
            finish();
        }
    }

    static Intent recognizeIntent(String lang) {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        String l = lang != null ? lang : "zh-TW";
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, l);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, l);
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, l.startsWith("zh") ? "請說話" : "Speak now");
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        return i;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        String text = null;
        if (requestCode == REQ && resultCode == RESULT_OK && data != null) {
            ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) text = r.get(0);
        }
        ZhuyinIME.onVoiceResult(text);
        finish();
        overridePendingTransition(0, 0);
    }
}

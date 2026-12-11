package tw.zhuyin.keyboard;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;

/**
 * Speech recognition inside the keyboard (like Gboard): the app being typed into never
 * loses focus, so the text always lands in the field. The phone's own recognition
 * service (usually Google's) does the listening; this app only gets the words back.
 */
final class VoiceInput implements RecognitionListener {

    interface Host {
        /** Listening state for the candidate bar: a status line, or null when finished. */
        void onVoiceStatus(String status);

        /** Words so far (shown as composing text). */
        void onVoicePartial(String text);

        /** Final words; null/empty = nothing recognised. */
        void onVoiceFinal(String text);

        /** Ended with an error; message for the user (may be null). */
        void onVoiceError(String message, boolean needsPermission);
    }

    private final Context ctx;
    private final Host host;
    private SpeechRecognizer sr;
    private boolean listening;
    private String lastPartial;

    VoiceInput(Context ctx, Host host) {
        this.ctx = ctx;
        this.host = host;
    }

    static boolean available(Context c) {
        try {
            return SpeechRecognizer.isRecognitionAvailable(c);
        } catch (RuntimeException e) {
            return false;
        }
    }

    static boolean hasPermission(Context c) {
        return Build.VERSION.SDK_INT < 23
                || c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    boolean isListening() {
        return listening;
    }

    String partial() {
        return lastPartial;
    }

    static Intent intent(String lang) {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        // Let people pause to think mid-sentence (honoured by some recognizers).
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, "tw.zhuyin.keyboard");
        return i;
    }

    void start(String lang) {
        cancel();
        try {
            sr = SpeechRecognizer.createSpeechRecognizer(ctx);
            sr.setRecognitionListener(this);
            lastPartial = null;
            listening = true;
            host.onVoiceStatus("準備中…");
            sr.startListening(intent(lang));
        } catch (RuntimeException e) {
            DebugLog.error("voice start", e);
            end();
            host.onVoiceError("無法啟動語音辨識", false);
        }
    }

    /** Done talking: deliver what was heard. */
    void stop() {
        if (sr != null && listening) {
            host.onVoiceStatus("辨識中…");
            try {
                sr.stopListening();
            } catch (RuntimeException e) {
                DebugLog.error("voice stop", e);
            }
        }
    }

    /** Abandon (keyboard hidden, another key pressed). */
    void cancel() {
        if (sr != null) {
            try {
                sr.cancel();
                sr.destroy();
            } catch (RuntimeException ignored) {
            }
        }
        sr = null;
        listening = false;
    }

    private void end() {
        listening = false;
        if (sr != null) {
            try {
                sr.destroy();
            } catch (RuntimeException ignored) {
            }
        }
        sr = null;
        host.onVoiceStatus(null);
    }

    private static String first(Bundle b) {
        if (b == null) return null;
        ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return r == null || r.isEmpty() ? null : r.get(0);
    }

    // ---------------------------------------------------------------- RecognitionListener

    @Override
    public void onReadyForSpeech(Bundle params) {
        if (listening) host.onVoiceStatus("請說話…");
    }

    @Override
    public void onBeginningOfSpeech() {
        if (listening) host.onVoiceStatus("聆聽中…");
    }

    @Override
    public void onRmsChanged(float rmsdB) {
    }

    @Override
    public void onBufferReceived(byte[] buffer) {
    }

    @Override
    public void onEndOfSpeech() {
        if (listening) host.onVoiceStatus("辨識中…");
    }

    @Override
    public void onError(int error) {
        if (!listening) return;
        DebugLog.log("voice error " + error);
        end();
        String msg;
        boolean perm = false;
        switch (error) {
            case SpeechRecognizer.ERROR_NO_MATCH:
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                msg = lastPartial == null ? "沒有聽到聲音,請再按一次 🎤" : null;
                break;
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
            case SpeechRecognizer.ERROR_SERVER:
                msg = "語音辨識需要網路(由 Google 語音服務處理),請檢查連線";
                break;
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                msg = null;
                perm = true;
                break;
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                msg = "語音辨識忙碌中,請稍後再試";
                break;
            case SpeechRecognizer.ERROR_CLIENT:
                msg = null;
                break;
            default:
                msg = "語音辨識發生錯誤(" + error + "),請再試一次";
        }
        host.onVoiceError(msg, perm);
    }

    @Override
    public void onResults(Bundle results) {
        if (!listening) return;
        String text = first(results);
        if (text == null || text.isEmpty()) text = lastPartial;
        end();
        host.onVoiceFinal(text);
    }

    @Override
    public void onPartialResults(Bundle partialResults) {
        if (!listening) return;
        String text = first(partialResults);
        if (text == null || text.isEmpty()) return;
        lastPartial = text;
        host.onVoicePartial(text);
    }

    @Override
    public void onEvent(int eventType, Bundle params) {
    }
}

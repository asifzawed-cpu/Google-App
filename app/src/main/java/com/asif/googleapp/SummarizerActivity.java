package com.asif.googleapp;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.view.MenuItem;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import com.chaquo.python.PyObject;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import java.util.Locale;

/** The original Gemini summarizer, kept as a secondary screen from the gallery menu. */
public class SummarizerActivity extends AppCompatActivity {

    private TextView statusView;
    private EditText inputText;
    private EditText apiKeyInput;
    private TextToSpeech tts;
    private SharedPreferences securePrefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_summarizer);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        statusView = findViewById(R.id.statusView);
        inputText = findViewById(R.id.inputText);
        apiKeyInput = findViewById(R.id.apiKeyInput);

        if (!Python.isStarted()) {
            Python.start(new AndroidPlatform(this));
        }

        initSecurePrefs();
        initTts();

        Button btnStorage = findViewById(R.id.btnStorage);
        Button btnAnalyze = findViewById(R.id.btnAnalyze);
        Button btnReadAloud = findViewById(R.id.btnReadAloud);
        Button btnLearnings = findViewById(R.id.btnLearnings);

        btnStorage.setOnClickListener(v -> requestAllFilesAccess());
        btnAnalyze.setOnClickListener(v -> runGeminiWithCache());
        btnReadAloud.setOnClickListener(v -> speakCurrentText());
        btnLearnings.setOnClickListener(v -> showSavedLearnings());
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void initSecurePrefs() {
        try {
            MasterKey masterKey = new MasterKey.Builder(this)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            securePrefs = EncryptedSharedPreferences.create(
                    this,
                    "secure_settings",
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );
            apiKeyInput.setText(securePrefs.getString("gemini_api_key", ""));
        } catch (Exception e) {
            securePrefs = getSharedPreferences("fallback_settings", MODE_PRIVATE);
        }
    }

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(Locale.getDefault());
            }
        });
    }

    private void requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } else {
            Toast.makeText(this, "Storage access ready.", Toast.LENGTH_SHORT).show();
        }
    }

    private void runGeminiWithCache() {
        String key = apiKeyInput.getText().toString().trim();
        securePrefs.edit().putString("gemini_api_key", key).apply();

        String text = inputText.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, "Paste or load document text first.", Toast.LENGTH_SHORT).show();
            return;
        }

        statusView.setText("Checking offline cache...");
        new Thread(() -> {
            Python py = Python.getInstance();
            PyObject module = py.getModule("gemini_cache");
            String result = module.callAttr(
                    "analyze_with_cache",
                    getFilesDir().getAbsolutePath(),
                    key,
                    text
            ).toString();
            runOnUiThread(() -> statusView.setText(result));
        }).start();
    }

    private void showSavedLearnings() {
        Python py = Python.getInstance();
        PyObject module = py.getModule("gemini_cache");
        String list = module.callAttr("list_saved_learnings", getFilesDir().getAbsolutePath()).toString();
        statusView.setText(list);
    }

    private void speakCurrentText() {
        String text = statusView.getText().toString().trim();
        if (!text.isEmpty() && tts != null) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "read_summary");
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
}

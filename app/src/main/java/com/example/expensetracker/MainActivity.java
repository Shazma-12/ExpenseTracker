package com.example.expensetracker;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.snackbar.Snackbar;

import java.io.File;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "smart_khata_prefs";
    private static final String KEY_THEME_MODE = "theme_mode";

    private DBHelper db;
    private RecyclerView recyclerView;
    private CoordinatorLayout rootLayout;
    private SharedPreferences prefs;
    private TextToSpeech tts;
    private boolean ttsReady = false;

    private TextView tvAppTitle, tvProfitLabel, tvTotalBalance, tvIncomeLabel, tvIncome,
            tvExpenseLabel, tvExpense, tvCylindersCount, tvTotalUdhaar, tvVersion;
    private Button btnLangToggle, btnThemeToggle, btnPeriodFilter, btnTabTrans, btnTabUdhaar, btnTabDeleted;
    private FloatingActionButton fabAdd;

    private boolean isUrdu = true;
    private int activeTab = 0; // 0 = Transactions, 1 = Udhaar, 2 = Deleted / Recycle Bin
    private boolean deletedShowingUdhaar = false;
    private int periodMode = 0; // 0 = Today (Daily), 1 = This Month, 2 = All Time
    private boolean isUnlocked = false;

    private EditText activeVoiceKgInput;
    private EditText activeVoiceRateInput;
    private EditText activeVoiceTotalInput;
    private EditText activeVoicePaidInput;
    private EditText activeVoiceNameInput;
    private EditText activeVoicePhoneInput;
    private RadioGroup activeVoiceTypeGroup;
    private int voiceTargetMode = 0; // 0 = Gas, 1 = Udhaar

    private final DecimalFormat moneyFormat = new DecimalFormat("#,##0.##");

    private final String[] categoriesUrdu = {
            "گیس فروخت (Sale)",
            "گیس ریفل / خریداری",
            "سلنڈر خریداری / مرمت",
            "دکان کرایہ / بل",
            "دیگر خرچہ / آمدنی"
    };
    private final String[] categoriesEng = {
            "Gas Sale",
            "Gas Refill / Purchase",
            "Cylinder / Repair",
            "Shop Rent / Bill",
            "Other"
    };

    private final ActivityResultLauncher<String> createBackupLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"), uri -> {
                if (uri == null) return;
                String json = db.exportBackupJson();
                boolean ok = OfflineReportHelper.writeTextToUri(this, uri, json);
                if (ok) {
                    db.setMeta("last_backup_at", DBHelper.getCurrentDateTime());
                    db.logAudit("EXPORT_BACKUP", "DATABASE", 0, "Exported offline JSON backup");
                    Toast.makeText(this, isUrdu ? "بیک اپ محفوظ ہو گیا" : "Backup saved", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, isUrdu ? "بیک اپ ناکام رہا" : "Backup failed", Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<String[]> restoreBackupLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null) return;
                String json = OfflineReportHelper.readTextFromUri(this, uri);
                if (json == null || json.trim().isEmpty()) {
                    Toast.makeText(this, isUrdu ? "فائل خالی یا ناقابلِ پڑتال ہے" : "Invalid backup file", Toast.LENGTH_SHORT).show();
                    return;
                }
                File safety = OfflineReportHelper.createSafetyBackup(this, db);
                boolean ok = db.importBackupJson(json);
                if (ok) {
                    loadData();
                    String msg = isUrdu
                            ? (safety != null ? "ڈیٹا بحال ہو گیا (سیفٹی بیک اپ محفوظ)" : "ڈیٹا بحال ہو گیا")
                            : (safety != null ? "Restored (safety backup saved)" : "Restored");
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, isUrdu ? "بحالی ناکام رہی" : "Restore failed", Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<String> micPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    launchSpeechRecognizer();
                } else {
                    Toast.makeText(this,
                            isUrdu ? "مائیک کی اجازت نہیں ملی — دستی انٹری استعمال کریں"
                                    : "Mic permission denied — use manual entry",
                            Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<Intent> voiceResultLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK || result.getData() == null) {
                    Toast.makeText(this,
                            isUrdu ? "آواز نہ سنی جا سکی — دستی یا بٹن انٹری استعمال کریں"
                                    : "Voice unavailable — use manual/quick buttons",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                ArrayList<String> matches = result.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (matches == null || matches.isEmpty()) return;

                String spoken = matches.get(0);
                VoiceEntryHelper.ParsedEntry parsed = VoiceEntryHelper.parse(spoken);
                showVoiceConfirmCard(parsed, spoken);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        int savedMode = prefs.getInt(KEY_THEME_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        AppCompatDelegate.setDefaultNightMode(savedMode);

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        db = new DBHelper(this);
        initTts();
        runSilentDailyBackupIfNeeded();

        rootLayout = findViewById(R.id.rootLayout);
        tvAppTitle = findViewById(R.id.tvAppTitle);
        tvProfitLabel = findViewById(R.id.tvProfitLabel);
        tvTotalBalance = findViewById(R.id.tvTotalBalance);
        tvIncomeLabel = findViewById(R.id.tvIncomeLabel);
        tvIncome = findViewById(R.id.tvIncome);
        tvExpenseLabel = findViewById(R.id.tvExpenseLabel);
        tvExpense = findViewById(R.id.tvExpense);
        tvCylindersCount = findViewById(R.id.tvCylindersCount);
        tvTotalUdhaar = findViewById(R.id.tvTotalUdhaar);
        tvVersion = findViewById(R.id.tvVersion);

        btnLangToggle = findViewById(R.id.btnLangToggle);
        btnThemeToggle = findViewById(R.id.btnTheme);
        btnPeriodFilter = findViewById(R.id.btnPeriodFilter);
        btnTabTrans = findViewById(R.id.btnTabTrans);
        btnTabUdhaar = findViewById(R.id.btnTabUdhaar);
        btnTabDeleted = findViewById(R.id.btnTabDeleted);
        fabAdd = findViewById(R.id.fabAdd);
        recyclerView = findViewById(R.id.recyclerViewMain);

        recyclerView.setLayoutManager(new LinearLayoutManager(this));

        btnLangToggle.setOnClickListener(v -> {
            isUrdu = !isUrdu;
            applyLanguage();
            loadData();
        });

        if (btnThemeToggle != null) {
            btnThemeToggle.setOnClickListener(v -> {
                int current = AppCompatDelegate.getDefaultNightMode();
                int next = (current == AppCompatDelegate.MODE_NIGHT_YES)
                        ? AppCompatDelegate.MODE_NIGHT_NO
                        : AppCompatDelegate.MODE_NIGHT_YES;

                prefs.edit().putInt(KEY_THEME_MODE, next).apply();
                AppCompatDelegate.setDefaultNightMode(next);
                updateThemeButtonText();
            });
        }

        btnPeriodFilter.setOnClickListener(v -> {
            periodMode = (periodMode + 1) % 3;
            applyLanguage();
            loadData();
        });

        btnTabTrans.setOnClickListener(v -> {
            activeTab = 0;
            updateTabStyles();
            loadData();
        });

        btnTabUdhaar.setOnClickListener(v -> {
            activeTab = 1;
            updateTabStyles();
            loadData();
        });

        if (btnTabDeleted != null) {
            btnTabDeleted.setOnClickListener(v -> {
                if (activeTab == 2) {
                    deletedShowingUdhaar = !deletedShowingUdhaar;
                } else {
                    activeTab = 2;
                    deletedShowingUdhaar = false;
                }
                updateTabStyles();
                loadData();
            });
        }

        if (tvVersion != null) {
            View.OnClickListener toolsClick = v -> showOfflineToolsDialog();
            tvVersion.setOnClickListener(toolsClick);
            tvVersion.setOnLongClickListener(v -> {
                showOfflineToolsDialog();
                return true;
            });
        }

        fabAdd.setOnClickListener(v -> {
            if (activeTab == 1) {
                showUdhaarDialog(null);
            } else {
                showAddMenuDialog();
            }
        });

        applyLanguage();
        updateTabStyles();
        loadData();

        if (!SecurityLockHelper.isLockEnabled(this)) {
            isUnlocked = true;
        }
    }

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int res = tts.setLanguage(new Locale("ur", "PK"));
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.ENGLISH);
                }
                ttsReady = true;
            }
        });
    }

    private void speakConfirm(String text) {
        if (ttsReady && tts != null) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "khata_confirm");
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

    private void runSilentDailyBackupIfNeeded() {
        String today = getTodayDate();
        String lastAuto = db.getMeta("last_auto_backup_day", "");
        if (!today.equals(lastAuto)) {
            File f = OfflineReportHelper.createSafetyBackup(this, db);
            if (f != null) {
                db.setMeta("last_auto_backup_day", today);
                db.logAudit("AUTO_BACKUP", "DATABASE", 0, f.getName());
            }
        }
    }

    private void migrateOldTransactionsToGas() {
        if ("1".equals(db.getMeta("migrated_old_gas_v14", "0"))) {
            Toast.makeText(this, isUrdu ? "پرانی انٹریز پہلے ہی منتقل ہو چکی ہیں" : "Already migrated", Toast.LENGTH_SHORT).show();
            return;
        }
        ArrayList<String[]> oldList = db.getAllTransactions("All");
        int count = 0;
        for (String[] row : oldList) {
            double amt = parseDoubleSafe(row[2]);
            int cyl = (int) parseDoubleSafe(row[5]);
            if (amt <= 0) continue;
            String type = "Income".equalsIgnoreCase(row[4]) ? "SALE" : "BUY";
            double kg = cyl > 0 ? cyl * 11.8 : 0;
            double rate = kg > 0 ? (amt / kg) : 0;
            if (db.insertGasEntry(type, kg, rate, amt, row[1], "", amt, "CASH", row[6])) {
                count++;
            }
        }
        db.setMeta("migrated_old_gas_v14", "1");
        db.logAudit("MIGRATE_GAS", "TRANSACTIONS", count, "Migrated old transactions to gas_entries");
        loadData();
        Toast.makeText(this,
                isUrdu ? count + " پرانی انٹریز گیس میں منتقل ہو گئیں" : count + " entries migrated",
                Toast.LENGTH_LONG).show();
    }

    private void showAddMenuDialog() {
        String[] options = isUrdu
                ? new String[]{
                "🟢 گیس خرید / فروخت (Per-KG + Voice)",
                "🔵 ادھار پرچی (3 خانے خودکار حساب)",
                "🟠 سلنڈر اسٹاک (بھرے / خالی / امانت)",
                "⚪ عام حساب / خرچہ"
        }
                : new String[]{
                "🟢 Gas Buy / Sale (Per-KG + Voice)",
                "🔵 Udhaar Slip (3 Auto Boxes)",
                "🟠 Cylinder Stock (Filled / Empty)",
                "⚪ General Transaction"
        };

        new AlertDialog.Builder(this)
                .setTitle(isUrdu ? "نیا اندراج" : "Add Entry")
                .setItems(options, (d, which) -> {
                    if (which == 0) showGasEntryDialog();
                    else if (which == 1) showUdhaarDialog(null);
                    else if (which == 2) showCylinderStockDialog();
                    else showTransactionDialog(null);
                })
                .show();
    }

    private void showCylinderStockDialog() {
        int[] st = db.getCylinderStock();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);

        EditText etFilled = new EditText(this);
        etFilled.setInputType(InputType.TYPE_CLASS_NUMBER);
        etFilled.setHint(isUrdu ? "بھرے سلنڈر (Filled)" : "Filled Cylinders");
        etFilled.setText(String.valueOf(st[0]));
        box.addView(etFilled);

        EditText etEmpty = new EditText(this);
        etEmpty.setInputType(InputType.TYPE_CLASS_NUMBER);
        etEmpty.setHint(isUrdu ? "خالی سلنڈر (Empty)" : "Empty Cylinders");
        etEmpty.setText(String.valueOf(st[1]));
        box.addView(etEmpty);

        EditText etDeposit = new EditText(this);
        etDeposit.setInputType(InputType.TYPE_CLASS_NUMBER);
        etDeposit.setHint(isUrdu ? "امانت / سیکیورٹی سلنڈر" : "Deposit Cylinders");
        etDeposit.setText(String.valueOf(st[2]));
        box.addView(etDeposit);

        EditText etLow = new EditText(this);
        etLow.setInputType(InputType.TYPE_CLASS_NUMBER);
        etLow.setHint(isUrdu ? "کم اسٹاک الرٹ حد" : "Low Stock Alert Threshold");
        etLow.setText(String.valueOf(st[3]));
        box.addView(etLow);

        new AlertDialog.Builder(this)
                .setTitle(isUrdu ? "🟠 سلنڈر اسٹاک" : "🟠 Cylinder Stock")
                .setView(box)
                .setPositiveButton(isUrdu ? "محفوظ کریں" : "Save", (d, w) -> {
                    int filled = (int) parseDoubleSafe(etFilled.getText().toString());
                    int empty = (int) parseDoubleSafe(etEmpty.getText().toString());
                    int dep = (int) parseDoubleSafe(etDeposit.getText().toString());
                    int low = (int) parseDoubleSafe(etLow.getText().toString());
                    db.setCylinderStock(filled, empty, dep, low);
                    loadData();
                })
                .setNegativeButton(isUrdu ? "منسوخ" : "Cancel", null)
                .show();
    }

    private void startVoiceForMode(int mode) {
        voiceTargetMode = mode;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            launchSpeechRecognizer();
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
        }
    }

    private void launchSpeechRecognizer() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ur-PK");
        intent.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false);
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT,
                isUrdu ? "بولیں: 4 کلو گیس ریٹ 300 یا علی 5000 دیے 2000"
                        : "Speak: 4 kg rate 300 sale or Ali 5000 paid 2000");

        try {
            voiceResultLauncher.launch(intent);
        } catch (ActivityNotFoundException ex) {
            Toast.makeText(this,
                    isUrdu ? "وائس سروس دستیاب نہیں — دستی انٹری استعمال کریں"
                            : "Voice service unavailable — use manual entry",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void showVoiceConfirmCard(VoiceEntryHelper.ParsedEntry parsed, String rawText) {
        double computedTotal = parsed.total > 0 ? parsed.total : (parsed.kg * parsed.ratePerKg);
        String summarySpeech = (voiceTargetMode == 0)
                ? (parsed.type + " " + parsed.kg + " kilo, total " + computedTotal)
                : ("Udhaar " + parsed.partyName + ", total " + computedTotal + ", paid " + parsed.paid);
        speakConfirm(summarySpeech);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        card.setPadding(pad, pad, pad, pad);
        card.setBackgroundColor(Color.parseColor("#F3E5F5"));

        TextView tvHeard = new TextView(this);
        tvHeard.setText((isUrdu ? "سنا گیا: " : "Heard: ") + rawText);
        tvHeard.setTextSize(15f);
        card.addView(tvHeard);

        TextView tvBig = new TextView(this);
        if (voiceTargetMode == 0) {
            tvBig.setText((isUrdu ? "قسم: " : "Type: ") + parsed.type
                    + "\nKG: " + parsed.kg
                    + "\nRate: Rs " + parsed.ratePerKg
                    + "\nTotal: Rs " + moneyFormat.format(computedTotal));
        } else {
            double rem = Math.max(0, computedTotal - parsed.paid);
            tvBig.setText((isUrdu ? "گاہک: " : "Name: ") + (parsed.partyName.isEmpty() ? "-" : parsed.partyName)
                    + "\nTotal: Rs " + moneyFormat.format(computedTotal)
                    + "\nPaid: Rs " + moneyFormat.format(parsed.paid)
                    + "\nBaqi: Rs " + moneyFormat.format(rem));
        }
        tvBig.setTextSize(20f);
        tvBig.setTypeface(tvBig.getTypeface(), Typeface.BOLD);
        tvBig.setTextColor(Color.parseColor("#311B92"));
        tvBig.setPadding(0, pad / 2, 0, pad / 2);
        card.addView(tvBig);

        Button btnSpeakAgain = new Button(this);
        btnSpeakAgain.setText(isUrdu ? "🔊 دوبارہ سنیں" : "🔊 Read Aloud");
        btnSpeakAgain.setOnClickListener(v -> speakConfirm(summarySpeech));
        card.addView(btnSpeakAgain);

        new AlertDialog.Builder(this)
                .setTitle(isUrdu ? "تصدیق کریں (Confirm)" : "Confirm Voice Entry")
                .setView(card)
                .setPositiveButton(isUrdu ? "✅ ٹھیک ہے، بھریں" : "✅ Apply", (d, w) ->
                        applyParsedVoiceToActiveDialog(parsed, rawText))
                .setNeutralButton(isUrdu ? "🎤 دوبارہ بولیں" : "🎤 Retry", (d, w) ->
                        launchSpeechRecognizer())
                .setNegativeButton(isUrdu ? "منسوخ" : "Cancel", null)
                .show();
    }

    private void applyParsedVoiceToActiveDialog(VoiceEntryHelper.ParsedEntry parsed, String rawText) {
        if (voiceTargetMode == 0) {
            if (activeVoiceTypeGroup != null) {
                activeVoiceTypeGroup.check("BUY".equals(parsed.type) ? R.id.rbExpense : R.id.rbIncome);
            }
            if (activeVoiceKgInput != null && parsed.kg > 0) {
                activeVoiceKgInput.setText(String.valueOf(parsed.kg));
            }
            if (activeVoiceRateInput != null && parsed.ratePerKg > 0) {
                activeVoiceRateInput.setText(String.valueOf(parsed.ratePerKg));
            }
            if (activeVoiceTotalInput != null && parsed.total > 0) {
                activeVoiceTotalInput.setText(String.valueOf(parsed.total));
            }
            if (activeVoicePaidInput != null && parsed.paid > 0) {
                activeVoicePaidInput.setText(String.valueOf(parsed.paid));
            }
        } else {
            if (activeVoiceNameInput != null && !parsed.partyName.isEmpty()) {
                activeVoiceNameInput.setText(parsed.partyName);
            }
            if (activeVoicePhoneInput != null && !parsed.phone.isEmpty()) {
                activeVoicePhoneInput.setText(parsed.phone);
            }
            if (activeVoiceTotalInput != null && parsed.total > 0) {
                activeVoiceTotalInput.setText(String.valueOf(parsed.total));
            }
            if (activeVoicePaidInput != null && parsed.paid > 0) {
                activeVoicePaidInput.setText(String.valueOf(parsed.paid));
            }
        }
        Toast.makeText(this, (isUrdu ? "بھر دیا گیا: " : "Applied: ") + rawText, Toast.LENGTH_SHORT).show();
    }

    private void showGasEntryDialog() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad, pad, pad);

        RadioGroup rgType = new RadioGroup(this);
        rgType.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton rbSale = new RadioButton(this);
        rbSale.setId(R.id.rbIncome);
        rbSale.setText(isUrdu ? "🟢 فروخت (SALE)" : "🟢 Sale");
        rbSale.setTextColor(Color.parseColor("#2E7D32"));
        rbSale.setChecked(true);
        RadioButton rbBuy = new RadioButton(this);
        rbBuy.setId(R.id.rbExpense);
        rbBuy.setText(isUrdu ? "🟠 خرید (BUY)" : "🟠 Buy");
        rbBuy.setTextColor(Color.parseColor("#EF6C00"));
        rgType.addView(rbSale);
        rgType.addView(rbBuy);
        container.addView(rgType);

        Button btnVoice = new Button(this);
        btnVoice.setText(isUrdu ? "🎤 بول کر بھریں (اردو / پنجابی)" : "🎤 Voice Fill (Urdu/Punjabi)");
        btnVoice.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#5E35B1")));
        btnVoice.setTextColor(Color.WHITE);
        btnVoice.setOnClickListener(v -> startVoiceForMode(0));
        container.addView(btnVoice);

        EditText etKg = new EditText(this);
        etKg.setHint(isUrdu ? "وزن (KG) — مثلاً 4" : "KG (e.g. 4)");
        etKg.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);

        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] presets = new String[]{"1", "2", "5", "11.8", "15"};
        for (String p : presets) {
            Button chip = new Button(this);
            chip.setText(p + "kg");
            chip.setOnClickListener(v -> etKg.setText(p));
            chipRow.addView(chip);
        }
        chipScroll.addView(chipRow);
        container.addView(chipScroll);
        container.addView(etKg);

        EditText etRate = new EditText(this);
        etRate.setHint(isUrdu ? "فی کلو ریٹ (Rs)" : "Rate per KG (Rs)");
        etRate.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        container.addView(etRate);

        EditText etTotal = new EditText(this);
        etTotal.setHint(isUrdu ? "کل رقم (خودکار)" : "Total Amount (Auto)");
        etTotal.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        container.addView(etTotal);

        EditText etPaid = new EditText(this);
        etPaid.setHint(isUrdu ? "وصول / ادا شدہ رقم (Rs)" : "Paid Amount (Rs)");
        etPaid.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        container.addView(etPaid);

        Spinner spMode = new Spinner(this);
        String[] modes = new String[]{"CASH", "UDHAAR", "BAKI"};
        spMode.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, modes));
        container.addView(spMode);

        TextWatcher calcWatcher = new TextWatcher() {
            boolean updating = false;
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (updating) return;
                updating = true;
                try {
                    double kg = parseDoubleSafe(etKg.getText().toString());
                    double rate = parseDoubleSafe(etRate.getText().toString());
                    if (kg > 0 && rate > 0) {
                        etTotal.setText(moneyFormat.format(kg * rate).replace(",", ""));
                    }
                } finally {
                    updating = false;
                }
            }
        };
        etKg.addTextChangedListener(calcWatcher);
        etRate.addTextChangedListener(calcWatcher);

        activeVoiceTypeGroup = rgType;
        activeVoiceKgInput = etKg;
        activeVoiceRateInput = etRate;
        activeVoiceTotalInput = etTotal;
        activeVoicePaidInput = etPaid;

        new AlertDialog.Builder(this)
                .setTitle(isUrdu ? "🟢 گیس فی کلو حساب" : "🟢 Gas Per-KG Entry")
                .setView(container)
                .setPositiveButton(isUrdu ? "محفوظ کریں" : "Save", (d, w) -> {
                    double kg = parseDoubleSafe(etKg.getText().toString());
                    double rate = parseDoubleSafe(etRate.getText().toString());
                    double total = parseDoubleSafe(etTotal.getText().toString());
                    double paid = parseDoubleSafe(etPaid.getText().toString());
                    if (kg <= 0 && total <= 0) return;

                    String type = rgType.getCheckedRadioButtonId() == R.id.rbExpense ? "BUY" : "SALE";
                    if (total <= 0) total = kg * rate;
                    String mode = spMode.getSelectedItem().toString();

                    db.insertGasEntry(type, kg, rate, total, "", "", paid, mode, DBHelper.getCurrentDateTime());
                    speakConfirm(type + " saved, total " + moneyFormat.format(total));
                    loadData();
                })
                .setNegativeButton(isUrdu ? "منسوخ" : "Cancel", null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (SecurityLockHelper.isLockEnabled(this) && !isUnlocked) {
            showUnlockPinDialog();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (SecurityLockHelper.isLockEnabled(this) && !isChangingConfigurations()) {
            isUnlocked = false;
        }
    }

    private void showUnlockPinDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setHint(isUrdu ? "4 یا زیادہ ہندسوں کا PIN" : "Enter PIN");

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(isUrdu ? "ایپ لاک (PIN)" : "App Lock")
                .setView(input)
                .setCancelable(false)
                .setPositiveButton(isUrdu ? "ان لاک" : "Unlock", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String pin = input.getText().toString().trim();
            if (SecurityLockHelper.verifyPin(this, pin)) {
                isUnlocked = true;
                dialog.dismiss();
            } else {
                input.setError(isUrdu ? "غلط PIN" : "Wrong PIN");
            }
        }));
        dialog.show();
    }

    private void showOfflineToolsDialog() {
        boolean lockOn = SecurityLockHelper.isLockEnabled(this);
        String[] options = isUrdu
                ? new String[]{
                "🟢 گیس انٹریز لسٹ (BUY/SALE)",
                "🔵 گاہکوں کا ادھار کھاتہ (Overdue + Reminder)",
                "🟠 سلنڈر اسٹاک سیٹ کریں",
                "🔄 پرانی انٹریز گیس میں منتقل کریں",
                "💾 آف لائن JSON بیک اپ محفوظ کریں",
                "♻️ بیک اپ سے ڈیٹا بحال کریں (Restore)",
                "📄 CSV رپورٹ ایکسپورٹ / شیئر کریں",
                "📋 آڈٹ لاگز دیکھیں (Audit Logs)",
                lockOn ? "🔓 PIN لاک بند کریں" : "🔒 PIN لاک لگائیں"
        }
                : new String[]{
                "🟢 Gas Entries List (BUY/SALE)",
                "🔵 Customer Udhaar Ledger (Overdue)",
                "🟠 Set Cylinder Stock",
                "🔄 Migrate Old Entries to Gas",
                "💾 Save Offline JSON Backup",
                "♻️ Restore from Backup",
                "📄 Export & Share CSV",
                "📋 View Audit Logs",
                lockOn ? "🔓 Disable PIN Lock" : "🔒 Set PIN Lock"
        };

        new AlertDialog.Builder(this)
                .setTitle(isUrdu ? "آف لائن ٹولز (v1.4)" : "Offline Tools (v1.4)")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        showGasEntriesDialog();
                    } else if (which == 1) {
                        showCustomerLedgerDialog();
                    } else if (which == 2) {
                        showCylinderStockDialog();
                    } else if (which == 3) {
                        migrateOldTransactionsToGas();
                    } else if (which == 4) {
                        createBackupLauncher.launch("SmartKhata_Backup_" + OfflineReportHelper.timestampForFile() + ".json");
                    } else if (which == 5) {
                        restoreBackupLauncher.launch(new String[]{"application/json", "text/*", "*/*"});
                    } else if (which == 6) {
                        File csv = OfflineReportHelper.exportTransactionsCsv(this, db);
                        if (csv != null) {
                            db.logAudit("EXPORT_CSV", "TRANSACTIONS", 0, csv.getName());
                            OfflineReportHelper.shareFile(this, csv, "text/csv");
                        } else {
                            Toast.makeText(this, isUrdu ? "CSV تیار نہ ہو سکی" : "CSV export failed", Toast.LENGTH_SHORT).show();
                        }
                    } else if (which == 7) {
                        showAuditLogsDialog();
                    } else if (which == 8) {
                        if (lockOn) {
                            SecurityLockHelper.disableLock(this);
                            isUnlocked = true;
                            Toast.makeText(this, isUrdu ? "PIN لاک بند ہو گیا" : "PIN lock disabled", Toast.LENGTH_SHORT).show();
                        } else {
                            showSetPinDialog();
                        }
                    }
                })
                .show();
    }

    private void showGasEntriesDialog() {
        ArrayList<String[]> entries = db.getAllGasEntries("All");
        if (entries.isEmpty()) {
            Toast.makeText(this, isUrdu ? "کوئی گیس انٹری نہیں" : "No gas entries yet", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            String[] r = entries.get(i);
            String badge = "BUY".equalsIgnoreCase(r[1]) ? "🟠 BUY" : "🟢 SALE";
            labels[i] = badge + " • " + r[2] + "kg @ " + r[3] + " = Rs " + r[4] + " (" + r[9] + ")";
        }
        new AlertDialog.Builder(this)
                .setTitle(isUrdu ? "گیس انٹریز (دبا کر حذف کریں)" : "Gas Entries (Tap to Delete)")
                .setItems(labels, (d, which) -> {
                    int id = Integer.parseInt(entries.get(which)[0]);
                    db.deleteGasEntry(id);
                    loadData();
                    Toast.makeText(this, isUrdu ? "حذف ہو گئی" : "Deleted", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(isUrdu ? "بند کریں" : "Close", null)
                .show();
    }

    private void showCustomerLedgerDialog() {
        ArrayList<String[]> ledger = db.getCustomerUdhaarLedger();
        if (ledger.isEmpty()) {
            Toast.makeText(this, isUrdu ? "کوئی ادھار ریکارڈ نہیں" : "No udhaar records", Toast.LENGTH_SHORT).show();
            return;
        }
        ArrayList<String[]> allSlips = db.getAllUdhaar();
        String[] labels = new String[ledger.size()];
        for (int i = 0; i < ledger.size(); i++) {
            String[] row = ledger.get(i);
            double rem = parseDoubleSafe(row[4]);
            int daysOld = getMaxDaysOldForCustomer(allSlips, row[0]);
            String overdueTag = (rem > 0 && daysOld >= 7) ? (" ⏰ OVERDUE (" + daysOld + "d)") : "";
            labels[i] = "🔵 " + row[0] + overdueTag + "\nTotal: Rs " + row[2] + " | Baqi: Rs " + row[4];
        }
        new AlertDialog.Builder(this)
                .setTitle(isUrdu ? "گاہکوں کا ادھار کھاتہ (یاد دہانی)" : "Customer Ledger (Reminder)")
                .setItems(labels, (d, which) -> {
                    String[] row = ledger.get(which);
                    sendReminderWhatsApp(row[0], row[1], row[4]);
                })
                .setNegativeButton(isUrdu ? "بند کریں" : "Close", null)
                .show();
    }

    private int getMaxDaysOldForCustomer(ArrayList<String[]> slips, String customerName) {
        long now = System.currentTimeMillis();
        SimpleDateFormat sdf = new SimpleDateFormat("dd-MM-yyyy", Locale.getDefault());
        int maxDays = 0;
        for (String[] s : slips) {
            if (!customerName.equals(s[1])) continue;
            if (parseDoubleSafe(s[6]) <= 0) continue;
            try {
                String datePart = s[7].length() >= 10 ? s[7].substring(0, 10) : s[7];
                Date parsed = sdf.parse(datePart);
                if (parsed != null) {
                    int days = (int) TimeUnit.MILLISECONDS.toDays(Math.max(0, now - parsed.getTime()));
                    if (days > maxDays) maxDays = days;
                }
            } catch (Exception ignored) {
            }
        }
        return maxDays;
    }

    private void sendReminderWhatsApp(String name, String rawPhone, String remaining) {
        String msg = isUrdu
                ? "السلام علیکم " + name + "، اسمارٹ کھاتہ سے یاد دہانی: آپ کا بقایا ادھار Rs " + remaining + " ہے۔ شکریہ!"
                : "Assalam-o-Alaikum " + name + ", Smart Khata reminder: pending balance is Rs " + remaining + ". Thank you!";
        String phone = rawPhone == null ? "" : rawPhone.replaceAll("[^0-9]", "");
        try {
            if (!phone.isEmpty()) {
                if (phone.startsWith("0")) phone = "92" + phone.substring(1);
                String url = "https://api.whatsapp.com/send?phone=" + phone + "&text=" + Uri.encode(msg);
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } else {
                Intent share = new Intent(Intent.ACTION_SEND);
                share.setType("text/plain");
                share.putExtra(Intent.EXTRA_TEXT, msg);
                startActivity(Intent.createChooser(share, isUrdu ? "یاد دہانی بھیجیں" : "Send Reminder"));
            }
        } catch (Exception e) {
            Toast.makeText(this, isUrdu ? "واٹس ایپ نہ کھل سکا" : "Unable to open WhatsApp", Toast.LENGTH_SHORT).show();
        }
    }

    private void showSetPinDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setHint(isUrdu ? "کم از کم 4 ہندسے" : "At least 4 digits");

        new AlertDialog.Builder(this)
                .setTitle(isUrdu ? "نیا PIN سیٹ کریں" : "Set PIN")
                .setView(input)
                .setPositiveButton(isUrdu ? "محفوظ کریں" : "Save", (d, w) -> {
                    String pin = input.getText().toString().trim();
                    if (SecurityLockHelper.setPin(this, pin)) {
                        isUnlocked = true;
                        db.logAudit("SET_PIN", "SECURITY", 0, "Offline PIN lock enabled");
                        Toast.makeText(this, isUrdu ? "PIN سیٹ ہو گیا" : "PIN set", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, isUrdu ? "کم از کم 4 ہندسے لکھیں" : "Enter at least 4 digits", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(isUrdu ? "منسوخ" : "Cancel", null)
                .show();
    }

    private void showAuditLogsDialog() {
        ArrayList<String[]> logs = db.getAuditLogs(30);
        if (logs.isEmpty()) {
            Toast.makeText(this, isUrdu ? "کوئی لاگ موجود نہیں" : "No audit logs yet", Toast.LENGTH_SHORT).show();
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (String[] row : logs) {
            sb.append("• [").append(row[5]).append("] ")
                    .append(row[1]).append(" — ").append(row[4]).append("\n\n");
        }
        new AlertDialog.Builder(this)
                .setTitle(isUrdu ? "آڈٹ لاگز" : "Audit Logs")
                .setMessage(sb.toString().trim())
                .setPositiveButton(isUrdu ? "بند کریں" : "Close", null)
                .show();
    }

    private void applyLanguage() {
        rootLayout.setLayoutDirection(isUrdu ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);

        if (isUrdu) {
            tvAppTitle.setText("اسمارٹ کھاتہ");
            btnLangToggle.setText("English");
            tvProfitLabel.setText("گیس منافع (ادھار الگ)");
            tvIncomeLabel.setText("فروخت (SALE)");
            tvExpenseLabel.setText("خرید (BUY)");
            btnTabTrans.setText("حساب");
            btnTabUdhaar.setText("ادھار");
            if (btnTabDeleted != null) {
                btnTabDeleted.setText(deletedShowingUdhaar ? "ادھار محذوف" : "محذوف");
            }

            if (periodMode == 0) btnPeriodFilter.setText("آج");
            else if (periodMode == 1) btnPeriodFilter.setText("مہینہ");
            else btnPeriodFilter.setText("مکمل");
        } else {
            tvAppTitle.setText("Smart Khata");
            btnLangToggle.setText("اردو");
            tvProfitLabel.setText("Gas Profit (Excl. Udhaar)");
            tvIncomeLabel.setText("Sale");
            tvExpenseLabel.setText("Buy");
            btnTabTrans.setText("Ledger");
            btnTabUdhaar.setText("Udhaar");
            if (btnTabDeleted != null) {
                btnTabDeleted.setText(deletedShowingUdhaar ? "Deleted Udhaar" : "Deleted");
            }

            if (periodMode == 0) btnPeriodFilter.setText("Today");
            else if (periodMode == 1) btnPeriodFilter.setText("Month");
            else btnPeriodFilter.setText("All");
        }

        updateVersionText();
        updateThemeButtonText();
    }

    private void updateVersionText() {
        if (tvVersion == null) return;

        String versionName = "1.4";
        try {
            PackageInfo pInfo = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (pInfo.versionName != null && !pInfo.versionName.isEmpty()) {
                versionName = pInfo.versionName;
            }
        } catch (PackageManager.NameNotFoundException e) {
            e.printStackTrace();
        }

        tvVersion.setText(isUrdu
                ? "ورژن " + versionName + " • شازمہ منور (ٹولز)"
                : "v" + versionName + " • Crafted by Shazma Munawar (Tools)");
    }

    private void updateThemeButtonText() {
        if (btnThemeToggle == null) return;

        int current = AppCompatDelegate.getDefaultNightMode();
        if (isUrdu) {
            btnThemeToggle.setText(current == AppCompatDelegate.MODE_NIGHT_YES ? "لائٹ" : "ڈارک");
        } else {
            btnThemeToggle.setText(current == AppCompatDelegate.MODE_NIGHT_YES ? "Light" : "Dark");
        }
    }

    private void updateTabStyles() {
        int activeTrans = Color.parseColor("#2E7D32");
        int activeUdhaar = Color.parseColor("#1565C0");
        int activeDeleted = Color.parseColor("#C62828");
        int inactiveBg = Color.parseColor("#E8EAF6");
        int inactiveText = Color.parseColor("#311B92");

        btnTabTrans.setBackgroundTintList(ColorStateList.valueOf(activeTab == 0 ? activeTrans : inactiveBg));
        btnTabTrans.setTextColor(activeTab == 0 ? Color.WHITE : inactiveText);

        btnTabUdhaar.setBackgroundTintList(ColorStateList.valueOf(activeTab == 1 ? activeUdhaar : inactiveBg));
        btnTabUdhaar.setTextColor(activeTab == 1 ? Color.WHITE : inactiveText);

        if (btnTabDeleted != null) {
            btnTabDeleted.setBackgroundTintList(ColorStateList.valueOf(activeTab == 2 ? activeDeleted : inactiveBg));
            btnTabDeleted.setTextColor(activeTab == 2 ? Color.WHITE : inactiveText);
        }
    }

    private String getTodayDate() {
        return new SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(new Date());
    }

    private String getMonthDate() {
        return new SimpleDateFormat("MM-yyyy", Locale.getDefault()).format(new Date());
    }

    private double parseDoubleSafe(String s) {
        if (s == null) return 0;
        String clean = s.replace(",", "").trim();
        if (clean.isEmpty()) return 0;
        try {
            return Double.parseDouble(clean);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void loadData() {
        String dateFilter = "";
        if (periodMode == 0) dateFilter = getTodayDate();
        else if (periodMode == 1) dateFilter = getMonthDate();

        double[] gas = db.getGasSummary(dateFilter);
        double[] trans = db.getSummary(dateFilter);
        int[] stock = db.getCylinderStock();

        double buyAmt = gas[0] > 0 ? gas[0] : trans[1];
        double buyKg = gas[1];
        double saleAmt = gas[3] > 0 ? gas[3] : trans[0];
        double saleKg = gas[4];
        double gasProfit = (gas[0] > 0 || gas[3] > 0) ? gas[6] : (trans[0] - trans[1]);
        double gasUdhaar = gas[7];
        double gasBaki = gas[8];

        double totalUdhaar = db.getTotalRemainingUdhaar() + gasUdhaar;
        boolean lowStock = stock[0] <= stock[3];

        tvTotalBalance.setText("Rs " + moneyFormat.format(gasProfit));
        tvIncome.setText("Rs " + moneyFormat.format(saleAmt));
        tvExpense.setText("Rs " + moneyFormat.format(buyAmt));

        String stockTag = (lowStock ? "⚠ " : "") + "F:" + stock[0] + " E:" + stock[1];
        if (isUrdu) {
            tvCylindersCount.setText("خرید: " + moneyFormat.format(buyKg) + "kg | فروخت: " + moneyFormat.format(saleKg) + "kg | " + stockTag);
            tvTotalUdhaar.setText("ادھار: Rs " + moneyFormat.format(totalUdhaar) + " | باقی: Rs " + moneyFormat.format(gasBaki));
        } else {
            tvCylindersCount.setText("Buy: " + moneyFormat.format(buyKg) + "kg | Sale: " + moneyFormat.format(saleKg) + "kg | " + stockTag);
            tvTotalUdhaar.setText("Udhaar: Rs " + moneyFormat.format(totalUdhaar) + " | Baki: Rs " + moneyFormat.format(gasBaki));
        }

        ArrayList<String[]> dataList;
        boolean isUdhaarList;

        if (activeTab == 0) {
            dataList = db.getAllTransactions("All");
            isUdhaarList = false;
        } else if (activeTab == 1) {
            dataList = db.getAllUdhaar();
            isUdhaarList = true;
        } else {
            dataList = deletedShowingUdhaar ? db.getDeletedUdhaar() : db.getDeletedTransactions();
            isUdhaarList = deletedShowingUdhaar;
        }

        ExpenseAdapter adapter = new ExpenseAdapter(dataList, isUdhaarList, isUrdu, new ExpenseAdapter.OnItemClickListener() {
            @Override
            public void onItemClick(String[] item) {
                if (activeTab == 2) showDeletedItemOptions(item, isUdhaarList);
                else showItemOptions(item);
            }

            @Override
            public void onItemLongClick(String[] item) {
                if (activeTab == 2) showDeletedItemOptions(item, isUdhaarList);
                else showItemOptions(item);
            }
        });
        recyclerView.setAdapter(adapter);
    }

    private void showItemOptions(String[] item) {
        String[] options = (activeTab == 1)
                ? (isUrdu
                ? new String[]{"💵 وصولی درج کریں (Partial Pay)", "🧾 تھرمل رسید / واٹس ایپ", "✏️ تبدیل کریں (Edit)", "🗑 محذوف میں بھیجیں"}
                : new String[]{"💵 Record Wasooli (Pay)", "🧾 Thermal Receipt / WhatsApp", "✏️ Edit / Update", "🗑 Move to Deleted"})
                : (isUrdu
                ? new String[]{"🧾 تھرمل رسید / واٹس ایپ", "✏️ تبدیل کریں (Edit)", "🗑 محذوف میں بھیجیں"}
                : new String[]{"🧾 Thermal Receipt / WhatsApp", "✏️ Edit / Update", "🗑 Move to Deleted"});

        new AlertDialog.Builder(this)
                .setTitle(isUrdu ? "آپشن منتخب کریں" : "Select Option")
                .setItems(options, (dialog, which) -> {
                    if (activeTab == 1) {
                        if (which == 0) showWasooliDialog(item);
                        else if (which == 1) sendWhatsAppReceipt(item);
                        else if (which == 2) showUdhaarDialog(item);
                        else if (which == 3) deleteCurrentItem(item, true);
                    } else {
                        if (which == 0) sendWhatsAppReceipt(item);
                        else if (which == 1) showTransactionDialog(item);
                        else if (which == 2) deleteCurrentItem(item, false);
                    }
                })
                .show();
    }

    private void showWasooliDialog(String[] item) {
        int id = Integer.parseInt(item[0]);
        EditText etPay = new EditText(this);
        etPay.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etPay.setHint(isUrdu ? "وصول شدہ رقم (باقی: Rs " + item[6] + ")" : "Amount received (Rem: Rs " + item[6] + ")");

        new AlertDialog.Builder(this)
                .setTitle(isUrdu ? "💵 وصولی — " + item[1] : "💵 Wasooli — " + item[1])
                .setView(etPay)
                .setPositiveButton(isUrdu ? "محفوظ کریں" : "Save", (d, w) -> {
                    double amt = parseDoubleSafe(etPay.getText().toString());
                    if (amt > 0 && db.recordUdhaarWasooli(id, amt)) {
                        speakConfirm("Wasooli " + amt + " saved");
                        loadData();
                    }
                })
                .setNegativeButton(isUrdu ? "منسوخ" : "Cancel", null)
                .show();
    }

    private void deleteCurrentItem(String[] item, boolean isUdhaar) {
        int id = Integer.parseInt(item[0]);
        if (isUdhaar) db.deleteUdhaar(id);
        else db.deleteTransaction(id);
        loadData();

        Snackbar.make(rootLayout,
                        isUrdu ? "محذوف میں منتقل ہو گیا" : "Moved to Deleted",
                        Snackbar.LENGTH_LONG)
                .setAction(isUrdu ? "واپس لائیں" : "Undo", v -> {
                    if (isUdhaar) db.restoreUdhaar(id);
                    else db.restoreTransaction(id);
                    loadData();
                })
                .show();
    }

    private void showDeletedItemOptions(String[] item, boolean isUdhaar) {
        String[] options = isUrdu
                ? new String[]{"♻️ بحال کریں (Restore)", "❌ ہمیشہ کے لیے ختم کریں"}
                : new String[]{"♻️ Restore", "❌ Delete Permanently"};

        new AlertDialog.Builder(this)
                .setTitle(isUrdu ? "محذوف ریکارڈ" : "Deleted Record")
                .setItems(options, (dialog, which) -> {
                    int id = Integer.parseInt(item[0]);
                    if (which == 0) {
                        if (isUdhaar) db.restoreUdhaar(id);
                        else db.restoreTransaction(id);
                        loadData();
                        Toast.makeText(this, isUrdu ? "بحال ہو گیا" : "Restored", Toast.LENGTH_SHORT).show();
                    } else if (which == 1) {
                        if (isUdhaar) db.deleteUdhaarPermanently(id);
                        else db.deleteTransactionPermanently(id);
                        loadData();
                        Toast.makeText(this, isUrdu ? "ہمیشہ کے لیے ختم ہو گیا" : "Deleted permanently", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void sendWhatsAppReceipt(String[] item) {
        String msg;
        String phone = "";

        if (activeTab == 1) {
            phone = item[2].replaceAll("[^0-9]", "");
            msg = "================================\n"
                    + "      SMART KHATA SLIP\n"
                    + "================================\n"
                    + "DATE : " + item[7] + "\n"
                    + "CUST : " + item[1] + "\n"
                    + "ITEM : " + item[3] + "\n"
                    + "--------------------------------\n"
                    + "TOTAL: Rs " + item[4] + "\n"
                    + "PAID : Rs " + item[5] + "\n"
                    + "BAQI : Rs " + item[6] + "\n"
                    + "================================\n"
                    + (isUrdu ? "آپ کے تعاون کا شکریہ!" : "Thank you for your business!");
        } else {
            msg = "================================\n"
                    + "      SMART KHATA SLIP\n"
                    + "================================\n"
                    + "DATE : " + item[6] + "\n"
                    + "DESC : " + item[1] + "\n"
                    + "TYPE : " + item[3] + "\n"
                    + (!item[5].equals("0") ? "CYL  : " + item[5] + "\n" : "")
                    + "--------------------------------\n"
                    + "AMT  : Rs " + item[2] + "\n"
                    + "================================\n"
                    + (isUrdu ? "آپ کے تعاون کا شکریہ!" : "Thank you for your business!");
        }

        try {
            if (!phone.isEmpty()) {
                if (phone.startsWith("0")) phone = "92" + phone.substring(1);
                String url = "https://api.whatsapp.com/send?phone=" + phone + "&text=" + Uri.encode(msg);
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } else {
                Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType("text/plain");
                intent.setPackage("com.whatsapp");
                intent.putExtra(Intent.EXTRA_TEXT, msg);
                startActivity(intent);
            }
        } catch (Exception e) {
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("text/plain");
            shareIntent.putExtra(Intent.EXTRA_TEXT, msg);
            startActivity(Intent.createChooser(shareIntent, isUrdu ? "رسید شیئر کریں" : "Share Receipt"));
        }
    }

    private void showTransactionDialog(String[] existingItem) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_add, null);
        RadioGroup rgType = view.findViewById(R.id.rgType);
        RadioButton rbIncome = view.findViewById(R.id.rbIncome);
        RadioButton rbExpense = view.findViewById(R.id.rbExpense);
        EditText etTitle = view.findViewById(R.id.etTitle);
        EditText etAmount = view.findViewById(R.id.etAmount);
        EditText etCylinders = view.findViewById(R.id.etCylinders);
        Spinner spinner = view.findViewById(R.id.spinnerCategory);

        String[] cats = isUrdu ? categoriesUrdu : categoriesEng;
        spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, cats));

        if (!isUrdu) {
            rbIncome.setText("Sale / Income");
            rbExpense.setText("Expense / Buy");
            etTitle.setHint("Detail (e.g. 15kg Cylinder Sale)");
            etAmount.setHint("Amount (Rs)");
            etCylinders.setHint("Cylinders count (optional)");
        }

        if (existingItem != null) {
            etTitle.setText(existingItem[1]);
            etAmount.setText(existingItem[2]);
            etCylinders.setText(existingItem[5]);
            if ("Income".equalsIgnoreCase(existingItem[4])) rbIncome.setChecked(true);
            else rbExpense.setChecked(true);
        }

        new AlertDialog.Builder(this)
                .setTitle(existingItem == null
                        ? (isUrdu ? "نیا حساب درج کریں" : "Add Transaction")
                        : (isUrdu ? "حساب تبدیل کریں" : "Update Transaction"))
                .setView(view)
                .setPositiveButton(isUrdu ? "محفوظ کریں" : "Save", (dialog, which) -> {
                    String title = etTitle.getText().toString().trim();
                    String amtStr = etAmount.getText().toString().trim();
                    String cylStr = etCylinders.getText().toString().trim();
                    if (title.isEmpty() || amtStr.isEmpty()) return;

                    double amount = parseDoubleSafe(amtStr);
                    int cyl = cylStr.isEmpty() ? 0 : Integer.parseInt(cylStr);
                    String type = rgType.getCheckedRadioButtonId() == R.id.rbIncome ? "Income" : "Expense";
                    String category = spinner.getSelectedItem().toString();
                    String date = (existingItem != null) ? existingItem[6] : DBHelper.getCurrentDateTime();

                    if (existingItem == null) {
                        db.insertTransaction(title, amount, category, type, cyl, date);
                    } else {
                        db.updateTransaction(Integer.parseInt(existingItem[0]), title, amount, category, type, cyl, date);
                    }
                    loadData();
                })
                .setNegativeButton(isUrdu ? "منسوخ" : "Cancel", null)
                .show();
    }

    private void showUdhaarDialog(String[] existingItem) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_udhaar, null);
        EditText etName = view.findViewById(R.id.etCustName);
        EditText etPhone = view.findViewById(R.id.etCustPhone);
        EditText etDetail = view.findViewById(R.id.etCustDetail);
        EditText etTotal = view.findViewById(R.id.etTotalBill);
        EditText etPaid = view.findViewById(R.id.etPaidAmount);

        TextView tvRemainingBox = new TextView(this);
        tvRemainingBox.setTextSize(17f);
        tvRemainingBox.setTypeface(tvRemainingBox.getTypeface(), Typeface.BOLD);
        tvRemainingBox.setTextColor(Color.parseColor("#C62828"));
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        tvRemainingBox.setPadding(pad, pad, pad, pad);

        Button btnVoice = new Button(this);
        btnVoice.setText(isUrdu ? "🎤 بول کر پرچی بھریں" : "🎤 Voice Fill Udhaar");
        btnVoice.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#1565C0")));
        btnVoice.setTextColor(Color.WHITE);
        btnVoice.setOnClickListener(v -> startVoiceForMode(1));

        LinearLayout targetContainer = findFirstLinearLayout(view);
        if (targetContainer != null) {
            targetContainer.addView(btnVoice, 0);
            targetContainer.addView(tvRemainingBox);
        }

        if (!isUrdu) {
            etName.setHint("Customer Name");
            etPhone.setHint("Phone (e.g. 03001234567)");
            etDetail.setHint("Detail (e.g. 1x 15kg Cylinder)");
            etTotal.setHint("Total Bill (Rs)");
            etPaid.setHint("Paid Amount (Rs)");
        }

        if (existingItem != null) {
            etName.setText(existingItem[1]);
            etPhone.setText(existingItem[2]);
            etDetail.setText(existingItem[3]);
            etTotal.setText(existingItem[4]);
            etPaid.setText(existingItem[5]);
        }

        TextWatcher remWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                double total = parseDoubleSafe(etTotal.getText().toString());
                double paid = parseDoubleSafe(etPaid.getText().toString());
                double rem = Math.max(0, total - paid);
                tvRemainingBox.setText((isUrdu ? "باقی رقم: Rs " : "Remaining: Rs ") + moneyFormat.format(rem));
            }
        };
        etTotal.addTextChangedListener(remWatcher);
        etPaid.addTextChangedListener(remWatcher);
        remWatcher.afterTextChanged(null);

        activeVoiceNameInput = etName;
        activeVoicePhoneInput = etPhone;
        activeVoiceTotalInput = etTotal;
        activeVoicePaidInput = etPaid;

        new AlertDialog.Builder(this)
                .setTitle(existingItem == null
                        ? (isUrdu ? "🔵 نیا ادھار درج کریں" : "🔵 Add Udhaar")
                        : (isUrdu ? "🔵 ادھار اپڈیٹ کریں" : "🔵 Update Udhaar"))
                .setView(view)
                .setPositiveButton(isUrdu ? "محفوظ کریں" : "Save", (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    String totalStr = etTotal.getText().toString().trim();
                    if (name.isEmpty() || totalStr.isEmpty()) return;

                    String phone = etPhone.getText().toString().trim();
                    String detail = etDetail.getText().toString().trim();
                    double total = parseDoubleSafe(totalStr);
                    double paid = parseDoubleSafe(etPaid.getText().toString());
                    String date = (existingItem != null) ? existingItem[7] : DBHelper.getCurrentDateTime();

                    if (existingItem == null) {
                        db.insertUdhaar(name, phone, detail, total, paid, date);
                    } else {
                        db.updateUdhaar(Integer.parseInt(existingItem[0]), name, phone, detail, total, paid, date);
                    }
                    loadData();
                })
                .setNegativeButton(isUrdu ? "منسوخ" : "Cancel", null)
                .show();
    }

    private LinearLayout findFirstLinearLayout(View v) {
        if (v instanceof LinearLayout) return (LinearLayout) v;
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                LinearLayout found = findFirstLinearLayout(vg.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }
}
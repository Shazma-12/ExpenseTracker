package com.example.expensetracker;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.snackbar.Snackbar;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "smart_khata_prefs";
    private static final String KEY_THEME_MODE = "theme_mode";

    private DBHelper db;
    private RecyclerView recyclerView;
    private CoordinatorLayout rootLayout;
    private SharedPreferences prefs;

    private TextView tvAppTitle, tvProfitLabel, tvTotalBalance, tvIncomeLabel, tvIncome,
            tvExpenseLabel, tvExpense, tvCylindersCount, tvTotalUdhaar, tvVersion;
    private Button btnLangToggle, btnThemeToggle, btnPeriodFilter, btnTabTrans, btnTabUdhaar, btnTabDeleted;
    private FloatingActionButton fabAdd;

    private boolean isUrdu = true;
    private int activeTab = 0; // 0 = Transactions, 1 = Udhaar, 2 = Deleted / Recycle Bin
    private boolean deletedShowingUdhaar = false;
    private int periodMode = 0; // 0 = Today (Daily), 1 = This Month, 2 = All Time
    private boolean isUnlocked = false;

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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        int savedMode = prefs.getInt(KEY_THEME_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        AppCompatDelegate.setDefaultNightMode(savedMode);

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        db = new DBHelper(this);

        // Bind Views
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

        // Offline Tools Menu: tap or long-press version text (no XML changes required)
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
                showTransactionDialog(null);
            }
        });

        applyLanguage();
        updateTabStyles();
        loadData();

        if (!SecurityLockHelper.isLockEnabled(this)) {
            isUnlocked = true;
        }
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
                "آف لائن JSON بیک اپ محفوظ کریں",
                "بیک اپ سے ڈیٹا بحال کریں (Restore)",
                "CSV رپورٹ ایکسپورٹ / شیئر کریں",
                "آڈٹ لاگز دیکھیں (Audit Logs)",
                lockOn ? "PIN لاک بند کریں" : "PIN لاک لگائیں"
        }
                : new String[]{
                "Save Offline JSON Backup",
                "Restore from Backup",
                "Export & Share CSV",
                "View Audit Logs",
                lockOn ? "Disable PIN Lock" : "Set PIN Lock"
        };

        new AlertDialog.Builder(this)
                .setTitle(isUrdu ? "آف لائن ٹولز (v1.1)" : "Offline Tools (v1.1)")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        createBackupLauncher.launch("SmartKhata_Backup_" + OfflineReportHelper.timestampForFile() + ".json");
                    } else if (which == 1) {
                        restoreBackupLauncher.launch(new String[]{"application/json", "text/*", "*/*"});
                    } else if (which == 2) {
                        File csv = OfflineReportHelper.exportTransactionsCsv(this, db);
                        if (csv != null) {
                            db.logAudit("EXPORT_CSV", "TRANSACTIONS", 0, csv.getName());
                            OfflineReportHelper.shareFile(this, csv, "text/csv");
                        } else {
                            Toast.makeText(this, isUrdu ? "CSV تیار نہ ہو سکی" : "CSV export failed", Toast.LENGTH_SHORT).show();
                        }
                    } else if (which == 3) {
                        showAuditLogsDialog();
                    } else if (which == 4) {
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
            tvProfitLabel.setText("منافع / بچت");
            tvIncomeLabel.setText("↓ فروخت (آمدنی)");
            tvExpenseLabel.setText("↑ خرچہ (خریداری)");
            btnTabTrans.setText("حساب کتاب");
            btnTabUdhaar.setText("ادھار کھاتہ");
            if (btnTabDeleted != null) {
                btnTabDeleted.setText(deletedShowingUdhaar ? "محذوف (ادھار)" : "محذوف");
            }

            if (periodMode == 0) btnPeriodFilter.setText("آج کا حساب");
            else if (periodMode == 1) btnPeriodFilter.setText("اس مہینے کا");
            else btnPeriodFilter.setText("مکمل حساب");
        } else {
            tvAppTitle.setText("Smart Khata");
            btnLangToggle.setText("اردو");
            tvProfitLabel.setText("Net Profit / Balance");
            tvIncomeLabel.setText("↓ Sale (Income)");
            tvExpenseLabel.setText("↑ Expense (Purchase)");
            btnTabTrans.setText("Transactions");
            btnTabUdhaar.setText("Udhaar Khata");
            if (btnTabDeleted != null) {
                btnTabDeleted.setText(deletedShowingUdhaar ? "Deleted (Udhaar)" : "Deleted");
            }

            if (periodMode == 0) btnPeriodFilter.setText("Today");
            else if (periodMode == 1) btnPeriodFilter.setText("This Month");
            else btnPeriodFilter.setText("All Time");
        }

        updateVersionText();
        updateThemeButtonText();
    }

    private void updateVersionText() {
        if (tvVersion == null) return;

        String versionName = "1.1";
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
            btnThemeToggle.setText(current == AppCompatDelegate.MODE_NIGHT_YES ? "لائٹ تھیم" : "ڈارک تھیم");
        } else {
            btnThemeToggle.setText(current == AppCompatDelegate.MODE_NIGHT_YES ? "Light Theme" : "Dark Theme");
        }
    }

    private void updateTabStyles() {
        int activeBg = Color.parseColor("#5E35B1");
        int inactiveBg = Color.parseColor("#E8EAF6");
        int inactiveText = Color.parseColor("#5E35B1");

        btnTabTrans.setBackgroundTintList(android.content.res.ColorStateList.valueOf(activeTab == 0 ? activeBg : inactiveBg));
        btnTabTrans.setTextColor(activeTab == 0 ? Color.WHITE : inactiveText);

        btnTabUdhaar.setBackgroundTintList(android.content.res.ColorStateList.valueOf(activeTab == 1 ? activeBg : inactiveBg));
        btnTabUdhaar.setTextColor(activeTab == 1 ? Color.WHITE : inactiveText);

        if (btnTabDeleted != null) {
            btnTabDeleted.setBackgroundTintList(android.content.res.ColorStateList.valueOf(activeTab == 2 ? Color.parseColor("#C62828") : inactiveBg));
            btnTabDeleted.setTextColor(activeTab == 2 ? Color.WHITE : inactiveText);
        }
    }

    private String getTodayDate() {
        return new SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(new Date());
    }

    private String getMonthDate() {
        return new SimpleDateFormat("MM-yyyy", Locale.getDefault()).format(new Date());
    }

    private void loadData() {
        String dateFilter = "";
        if (periodMode == 0) dateFilter = getTodayDate();
        else if (periodMode == 1) dateFilter = getMonthDate();

        double[] summary = db.getSummary(dateFilter);
        double income = summary[0];
        double expense = summary[1];
        int cylindersSold = (int) summary[2];
        double profit = income - expense;
        double totalUdhaar = db.getTotalRemainingUdhaar();

        tvTotalBalance.setText("Rs " + profit);
        tvIncome.setText("Rs " + income);
        tvExpense.setText("Rs " + expense);

        if (isUrdu) {
            tvCylindersCount.setText("سلنڈر فروخت: " + cylindersSold);
            tvTotalUdhaar.setText("کل ادھار: Rs " + totalUdhaar);
        } else {
            tvCylindersCount.setText("Cylinders Sold: " + cylindersSold);
            tvTotalUdhaar.setText("Total Udhaar: Rs " + totalUdhaar);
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
        String[] options = isUrdu
                ? new String[]{"واٹس ایپ رسید بھیجیں", "تبدیل کریں (Edit)", "محذوف میں بھیجیں (Delete)"}
                : new String[]{"Send WhatsApp Receipt", "Edit / Update", "Move to Deleted"};

        new AlertDialog.Builder(this)
                .setTitle(isUrdu ? "آپشن منتخب کریں" : "Select Option")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        sendWhatsAppReceipt(item);
                    } else if (which == 1) {
                        if (activeTab == 1) showUdhaarDialog(item);
                        else showTransactionDialog(item);
                    } else if (which == 2) {
                        int id = Integer.parseInt(item[0]);
                        boolean isUdhaar = (activeTab == 1);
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
                })
                .show();
    }

    private void showDeletedItemOptions(String[] item, boolean isUdhaar) {
        String[] options = isUrdu
                ? new String[]{"بحال کریں (Restore)", "ہمیشہ کے لیے ختم کریں"}
                : new String[]{"Restore", "Delete Permanently"};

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
            if (isUrdu) {
                msg = "اسمارٹ کھاتہ - رسید\n"
                        + "تاریخ: " + item[7] + "\n"
                        + "گاہک: " + item[1] + "\n"
                        + "تفصیل: " + item[3] + "\n"
                        + "--------------------\n"
                        + "کل بل: Rs " + item[4] + "\n"
                        + "وصول رقم: Rs " + item[5] + "\n"
                        + "بقایا ادھار: Rs " + item[6] + "\n"
                        + "--------------------\n"
                        + "آپ کے تعاون کا شکریہ!";
            } else {
                msg = "Smart Khata - Receipt\n"
                        + "Date: " + item[7] + "\n"
                        + "Customer: " + item[1] + "\n"
                        + "Item: " + item[3] + "\n"
                        + "--------------------\n"
                        + "Total Bill: Rs " + item[4] + "\n"
                        + "Paid: Rs " + item[5] + "\n"
                        + "Remaining: Rs " + item[6] + "\n"
                        + "--------------------\n"
                        + "Thank you for your business!";
            }
        } else {
            if (isUrdu) {
                msg = "اسمارٹ کھاتہ - رسید\n"
                        + "تاریخ: " + item[6] + "\n"
                        + "تفصیل: " + item[1] + "\n"
                        + "قسم: " + item[3] + "\n"
                        + (!item[5].equals("0") ? "سلنڈر: " + item[5] + "\n" : "")
                        + "--------------------\n"
                        + "رقم: Rs " + item[2] + "\n"
                        + "--------------------\n"
                        + "آپ کے تعاون کا شکریہ!";
            } else {
                msg = "Smart Khata - Receipt\n"
                        + "Date: " + item[6] + "\n"
                        + "Detail: " + item[1] + "\n"
                        + "Category: " + item[3] + "\n"
                        + (!item[5].equals("0") ? "Cylinders: " + item[5] + "\n" : "")
                        + "--------------------\n"
                        + "Amount: Rs " + item[2] + "\n"
                        + "--------------------\n"
                        + "Thank you for your business!";
            }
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

                    double amount = Double.parseDouble(amtStr);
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

        new AlertDialog.Builder(this)
                .setTitle(existingItem == null
                        ? (isUrdu ? "نیا ادھار درج کریں" : "Add Udhaar")
                        : (isUrdu ? "ادھار اپڈیٹ کریں" : "Update Udhaar"))
                .setView(view)
                .setPositiveButton(isUrdu ? "محفوظ کریں" : "Save", (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    String totalStr = etTotal.getText().toString().trim();
                    if (name.isEmpty() || totalStr.isEmpty()) return;

                    String phone = etPhone.getText().toString().trim();
                    String detail = etDetail.getText().toString().trim();
                    double total = Double.parseDouble(totalStr);
                    String paidStr = etPaid.getText().toString().trim();
                    double paid = paidStr.isEmpty() ? 0 : Double.parseDouble(paidStr);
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
}
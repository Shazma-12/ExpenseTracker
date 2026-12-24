package com.example.expensetracker;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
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

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.snackbar.Snackbar;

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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        // Saved Light/Dark theme apply karein (super.onCreate & setContentView se pehle)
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
        btnTabDeleted = findViewById(R.id.btnTabDeleted); // Optional in XML (safe null check below)
        fabAdd = findViewById(R.id.fabAdd);
        recyclerView = findViewById(R.id.recyclerViewMain);

        recyclerView.setLayoutManager(new LinearLayoutManager(this));

        // Language Toggle
        btnLangToggle.setOnClickListener(v -> {
            isUrdu = !isUrdu;
            applyLanguage();
            loadData();
        });

        // Light / Dark Theme Toggle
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

        // Period Filter (Today -> Monthly -> All)
        btnPeriodFilter.setOnClickListener(v -> {
            periodMode = (periodMode + 1) % 3;
            applyLanguage();
            loadData();
        });

        // Tabs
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

        // Floating + Button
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

        String versionName = "1.0";
        try {
            PackageInfo pInfo = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (pInfo.versionName != null && !pInfo.versionName.isEmpty()) {
                versionName = pInfo.versionName;
            }
        } catch (PackageManager.NameNotFoundException e) {
            e.printStackTrace();
        }

        tvVersion.setText(isUrdu
                ? "ورژن " + versionName + " • شازمہ منور"
                : "v" + versionName + " • Crafted by Shazma Munawar");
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
        // 1. Update Summary Dashboard (ignores soft-deleted rows)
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

        // 2. Load List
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
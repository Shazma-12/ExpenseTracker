package com.example.expensetracker;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;

public class DBHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "GasShopDB.db";
    private static final int DB_VERSION = 2;

    // Table 1: Sale, Purchase & Expenses
    private static final String TABLE_TRANS = "transactions";
    // Table 2: Udhaar Khata (Customer Credit Ledger)
    private static final String TABLE_UDHAAR = "udhaar";

    public DBHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        // 1. Transactions Table (includes cylinders count)
        db.execSQL("CREATE TABLE " + TABLE_TRANS + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "title TEXT, " +
                "amount REAL, " +
                "category TEXT, " +
                "type TEXT, " +        // "Income" (Sale) or "Expense" (Purchase/Bill)
                "cylinders INTEGER DEFAULT 0, " +
                "date TEXT)");

        // 2. Udhaar Khata Table
        db.execSQL("CREATE TABLE " + TABLE_UDHAAR + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "customer_name TEXT, " +
                "phone TEXT, " +
                "detail TEXT, " +
                "total_amount REAL, " +
                "paid_amount REAL, " +
                "remaining_amount REAL, " +
                "date TEXT)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_TRANS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_UDHAAR);
        onCreate(db);
    }

    // ==================== TRANSACTIONS (SALE / EXPENSE) ====================

    public boolean insertTransaction(String title, double amount, String category, String type, int cylinders, String date) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("title", title);
        cv.put("amount", amount);
        cv.put("category", category);
        cv.put("type", type);
        cv.put("cylinders", cylinders);
        cv.put("date", date);
        long result = db.insert(TABLE_TRANS, null, cv);
        return result != -1;
    }

    public boolean updateTransaction(int id, String title, double amount, String category, String type, int cylinders, String date) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("title", title);
        cv.put("amount", amount);
        cv.put("category", category);
        cv.put("type", type);
        cv.put("cylinders", cylinders);
        cv.put("date", date);
        int result = db.update(TABLE_TRANS, cv, "id=?", new String[]{String.valueOf(id)});
        return result > 0;
    }

    public boolean deleteTransaction(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        return db.delete(TABLE_TRANS, "id=?", new String[]{String.valueOf(id)}) > 0;
    }

    public ArrayList<String[]> getAllTransactions(String filter) {
        ArrayList<String[]> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor;

        if (filter.equals("Income") || filter.equals("Expense")) {
            cursor = db.rawQuery("SELECT * FROM " + TABLE_TRANS + " WHERE type=? ORDER BY id DESC", new String[]{filter});
        } else {
            cursor = db.rawQuery("SELECT * FROM " + TABLE_TRANS + " ORDER BY id DESC", null);
        }

        if (cursor.moveToFirst()) {
            do {
                list.add(new String[]{
                        String.valueOf(cursor.getInt(0)),    // 0: id
                        cursor.getString(1),                 // 1: title
                        String.valueOf(cursor.getDouble(2)), // 2: amount
                        cursor.getString(3),                 // 3: category
                        cursor.getString(4),                 // 4: type
                        String.valueOf(cursor.getInt(5)),    // 5: cylinders
                        cursor.getString(6)                  // 6: date
                });
            } while (cursor.moveToNext());
        }
        cursor.close();
        return list;
    }

    // Get Total Income, Expense & Cylinders by Date Prefix (e.g. "24-12-2026" for daily, "12-2026" for monthly)
    public double[] getSummary(String dateFilter) {
        double income = 0, expense = 0, cylindersSold = 0;
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor;

        if (dateFilter == null || dateFilter.isEmpty()) {
            cursor = db.rawQuery("SELECT type, amount, cylinders FROM " + TABLE_TRANS, null);
        } else {
            cursor = db.rawQuery("SELECT type, amount, cylinders FROM " + TABLE_TRANS + " WHERE date LIKE ?", new String[]{"%" + dateFilter});
        }

        if (cursor.moveToFirst()) {
            do {
                String type = cursor.getString(0);
                double amount = cursor.getDouble(1);
                int cyl = cursor.getInt(2);
                if ("Income".equalsIgnoreCase(type)) {
                    income += amount;
                    cylindersSold += cyl;
                } else {
                    expense += amount;
                }
            } while (cursor.moveToNext());
        }
        cursor.close();
        return new double[]{income, expense, cylindersSold};
    }

    // ==================== UDHAAR KHATA (CREDIT LEDGER) ====================

    public boolean insertUdhaar(String name, String phone, String detail, double total, double paid, String date) {
        SQLiteDatabase db = this.getWritableDatabase();
        double remaining = total - paid;
        if (remaining < 0) remaining = 0;

        ContentValues cv = new ContentValues();
        cv.put("customer_name", name);
        cv.put("phone", phone);
        cv.put("detail", detail);
        cv.put("total_amount", total);
        cv.put("paid_amount", paid);
        cv.put("remaining_amount", remaining);
        cv.put("date", date);
        return db.insert(TABLE_UDHAAR, null, cv) != -1;
    }

    public boolean updateUdhaar(int id, String name, String phone, String detail, double total, double paid, String date) {
        SQLiteDatabase db = this.getWritableDatabase();
        double remaining = total - paid;
        if (remaining < 0) remaining = 0;

        ContentValues cv = new ContentValues();
        cv.put("customer_name", name);
        cv.put("phone", phone);
        cv.put("detail", detail);
        cv.put("total_amount", total);
        cv.put("paid_amount", paid);
        cv.put("remaining_amount", remaining);
        cv.put("date", date);
        return db.update(TABLE_UDHAAR, cv, "id=?", new String[]{String.valueOf(id)}) > 0;
    }

    public boolean deleteUdhaar(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        return db.delete(TABLE_UDHAAR, "id=?", new String[]{String.valueOf(id)}) > 0;
    }

    public ArrayList<String[]> getAllUdhaar() {
        ArrayList<String[]> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.rawQuery("SELECT * FROM " + TABLE_UDHAAR + " ORDER BY id DESC", null);

        if (cursor.moveToFirst()) {
            do {
                list.add(new String[]{
                        String.valueOf(cursor.getInt(0)),    // 0: id
                        cursor.getString(1),                 // 1: customer_name
                        cursor.getString(2),                 // 2: phone
                        cursor.getString(3),                 // 3: detail
                        String.valueOf(cursor.getDouble(4)), // 4: total_amount
                        String.valueOf(cursor.getDouble(5)), // 5: paid_amount
                        String.valueOf(cursor.getDouble(6)), // 6: remaining_amount
                        cursor.getString(7)                  // 7: date
                });
            } while (cursor.moveToNext());
        }
        cursor.close();
        return list;
    }

    public double getTotalRemainingUdhaar() {
        double total = 0;
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.rawQuery("SELECT SUM(remaining_amount) FROM " + TABLE_UDHAAR, null);
        if (cursor.moveToFirst()) {
            total = cursor.getDouble(0);
        }
        cursor.close();
        return total;
    }
}
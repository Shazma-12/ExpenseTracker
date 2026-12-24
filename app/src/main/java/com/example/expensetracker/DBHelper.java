package com.example.expensetracker;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class DBHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "GasShopDB.db";
    private static final int DB_VERSION = 4; // Upgraded from 3 -> 4 for audit_logs & app_meta

    private static final String TABLE_TRANS = "transactions";
    private static final String TABLE_UDHAAR = "udhaar";
    private static final String TABLE_AUDIT = "audit_logs";
    private static final String TABLE_META = "app_meta";

    public DBHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_TRANS + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "title TEXT, " +
                "amount REAL, " +
                "category TEXT, " +
                "type TEXT, " +
                "cylinders INTEGER DEFAULT 0, " +
                "date TEXT, " +
                "is_deleted INTEGER DEFAULT 0, " +
                "deleted_at TEXT)");

        db.execSQL("CREATE TABLE " + TABLE_UDHAAR + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "customer_name TEXT, " +
                "phone TEXT, " +
                "detail TEXT, " +
                "total_amount REAL, " +
                "paid_amount REAL, " +
                "remaining_amount REAL, " +
                "date TEXT, " +
                "is_deleted INTEGER DEFAULT 0, " +
                "deleted_at TEXT)");

        createV4Tables(db);
    }

    private void createV4Tables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_AUDIT + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "action TEXT NOT NULL, " +
                "entity_type TEXT NOT NULL, " +
                "entity_id INTEGER, " +
                "summary TEXT, " +
                "created_at TEXT NOT NULL)");

        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_META + " (" +
                "meta_key TEXT PRIMARY KEY, " +
                "meta_value TEXT)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.beginTransaction();
        try {
            if (oldVersion < 3) {
                addColumnIfMissing(db, TABLE_TRANS, "is_deleted", "INTEGER DEFAULT 0");
                addColumnIfMissing(db, TABLE_TRANS, "deleted_at", "TEXT");
                addColumnIfMissing(db, TABLE_UDHAAR, "is_deleted", "INTEGER DEFAULT 0");
                addColumnIfMissing(db, TABLE_UDHAAR, "deleted_at", "TEXT");
            }
            if (oldVersion < 4) {
                createV4Tables(db);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private void addColumnIfMissing(SQLiteDatabase db, String table, String column, String definition) {
        Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null);
        boolean exists = false;
        if (c.moveToFirst()) {
            int nameIdx = c.getColumnIndex("name");
            do {
                if (nameIdx != -1 && column.equalsIgnoreCase(c.getString(nameIdx))) {
                    exists = true;
                    break;
                }
            } while (c.moveToNext());
        }
        c.close();
        if (!exists) {
            db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
    }

    public static String getCurrentDateTime() {
        return new SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale.getDefault()).format(new Date());
    }

    private String resolveDate(String date) {
        if (date == null || date.trim().isEmpty()) {
            return getCurrentDateTime();
        }
        return date.trim();
    }

    // ==================== AUDIT LOGS & APP META ====================

    public void logAudit(String action, String entityType, int entityId, String summary) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("action", action);
        cv.put("entity_type", entityType);
        cv.put("entity_id", entityId);
        cv.put("summary", summary);
        cv.put("created_at", getCurrentDateTime());
        db.insert(TABLE_AUDIT, null, cv);
    }

    public ArrayList<String[]> getAuditLogs(int limit) {
        ArrayList<String[]> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor c = db.rawQuery(
                "SELECT id, action, entity_type, entity_id, summary, created_at FROM " + TABLE_AUDIT +
                        " ORDER BY id DESC LIMIT ?",
                new String[]{String.valueOf(limit)});
        if (c.moveToFirst()) {
            do {
                list.add(new String[]{
                        String.valueOf(c.getInt(0)),
                        c.getString(1),
                        c.getString(2),
                        String.valueOf(c.getInt(3)),
                        c.getString(4),
                        c.getString(5)
                });
            } while (c.moveToNext());
        }
        c.close();
        return list;
    }

    public void setMeta(String key, String value) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("meta_key", key);
        cv.put("meta_value", value);
        db.insertWithOnConflict(TABLE_META, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public String getMeta(String key, String defaultValue) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor c = db.rawQuery(
                "SELECT meta_value FROM " + TABLE_META + " WHERE meta_key=?",
                new String[]{key});
        String val = defaultValue;
        if (c.moveToFirst()) {
            val = c.getString(0);
        }
        c.close();
        return val;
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
        cv.put("date", resolveDate(date));
        cv.put("is_deleted", 0);
        cv.putNull("deleted_at");
        long id = db.insert(TABLE_TRANS, null, cv);
        if (id != -1) {
            logAudit("CREATE", "TRANSACTION", (int) id, type + ": " + title + " (" + amount + ")");
            return true;
        }
        return false;
    }

    public boolean updateTransaction(int id, String title, double amount, String category, String type, int cylinders, String date) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("title", title);
        cv.put("amount", amount);
        cv.put("category", category);
        cv.put("type", type);
        cv.put("cylinders", cylinders);
        cv.put("date", resolveDate(date));
        int result = db.update(TABLE_TRANS, cv, "id=?", new String[]{String.valueOf(id)});
        if (result > 0) {
            logAudit("UPDATE", "TRANSACTION", id, type + ": " + title + " (" + amount + ")");
            return true;
        }
        return false;
    }

    public boolean deleteTransaction(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("is_deleted", 1);
        cv.put("deleted_at", getCurrentDateTime());
        boolean ok = db.update(TABLE_TRANS, cv, "id=?", new String[]{String.valueOf(id)}) > 0;
        if (ok) logAudit("SOFT_DELETE", "TRANSACTION", id, "Moved to recycle bin");
        return ok;
    }

    public boolean restoreTransaction(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("is_deleted", 0);
        cv.putNull("deleted_at");
        boolean ok = db.update(TABLE_TRANS, cv, "id=?", new String[]{String.valueOf(id)}) > 0;
        if (ok) logAudit("RESTORE", "TRANSACTION", id, "Restored from recycle bin");
        return ok;
    }

    public boolean deleteTransactionPermanently(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        boolean ok = db.delete(TABLE_TRANS, "id=?", new String[]{String.valueOf(id)}) > 0;
        if (ok) logAudit("DELETE_PERMANENT", "TRANSACTION", id, "Permanently deleted");
        return ok;
    }

    public ArrayList<String[]> getAllTransactions(String filter) {
        ArrayList<String[]> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor;

        if ("Income".equals(filter) || "Expense".equals(filter)) {
            cursor = db.rawQuery(
                    "SELECT * FROM " + TABLE_TRANS + " WHERE is_deleted=0 AND type=? ORDER BY id DESC",
                    new String[]{filter});
        } else {
            cursor = db.rawQuery(
                    "SELECT * FROM " + TABLE_TRANS + " WHERE is_deleted=0 ORDER BY id DESC",
                    null);
        }

        if (cursor.moveToFirst()) {
            do {
                list.add(new String[]{
                        String.valueOf(cursor.getInt(0)),
                        cursor.getString(1),
                        String.valueOf(cursor.getDouble(2)),
                        cursor.getString(3),
                        cursor.getString(4),
                        String.valueOf(cursor.getInt(5)),
                        cursor.getString(6),
                        cursor.getString(8)
                });
            } while (cursor.moveToNext());
        }
        cursor.close();
        return list;
    }

    public ArrayList<String[]> getDeletedTransactions() {
        ArrayList<String[]> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT * FROM " + TABLE_TRANS + " WHERE is_deleted=1 ORDER BY id DESC",
                null);

        if (cursor.moveToFirst()) {
            do {
                list.add(new String[]{
                        String.valueOf(cursor.getInt(0)),
                        cursor.getString(1),
                        String.valueOf(cursor.getDouble(2)),
                        cursor.getString(3),
                        cursor.getString(4),
                        String.valueOf(cursor.getInt(5)),
                        cursor.getString(6),
                        cursor.getString(8)
                });
            } while (cursor.moveToNext());
        }
        cursor.close();
        return list;
    }

    public double[] getSummary(String dateFilter) {
        double income = 0, expense = 0, cylindersSold = 0;
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor;

        if (dateFilter == null || dateFilter.isEmpty()) {
            cursor = db.rawQuery(
                    "SELECT type, amount, cylinders FROM " + TABLE_TRANS + " WHERE is_deleted=0",
                    null);
        } else {
            cursor = db.rawQuery(
                    "SELECT type, amount, cylinders FROM " + TABLE_TRANS + " WHERE is_deleted=0 AND date LIKE ?",
                    new String[]{"%" + dateFilter + "%"});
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
        cv.put("date", resolveDate(date));
        cv.put("is_deleted", 0);
        cv.putNull("deleted_at");
        long id = db.insert(TABLE_UDHAAR, null, cv);
        if (id != -1) {
            logAudit("CREATE", "UDHAAR", (int) id, name + " total: " + total + ", rem: " + remaining);
            return true;
        }
        return false;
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
        cv.put("date", resolveDate(date));
        boolean ok = db.update(TABLE_UDHAAR, cv, "id=?", new String[]{String.valueOf(id)}) > 0;
        if (ok) logAudit("UPDATE", "UDHAAR", id, name + " rem: " + remaining);
        return ok;
    }

    public boolean deleteUdhaar(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("is_deleted", 1);
        cv.put("deleted_at", getCurrentDateTime());
        boolean ok = db.update(TABLE_UDHAAR, cv, "id=?", new String[]{String.valueOf(id)}) > 0;
        if (ok) logAudit("SOFT_DELETE", "UDHAAR", id, "Moved to recycle bin");
        return ok;
    }

    public boolean restoreUdhaar(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("is_deleted", 0);
        cv.putNull("deleted_at");
        boolean ok = db.update(TABLE_UDHAAR, cv, "id=?", new String[]{String.valueOf(id)}) > 0;
        if (ok) logAudit("RESTORE", "UDHAAR", id, "Restored from recycle bin");
        return ok;
    }

    public boolean deleteUdhaarPermanently(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        boolean ok = db.delete(TABLE_UDHAAR, "id=?", new String[]{String.valueOf(id)}) > 0;
        if (ok) logAudit("DELETE_PERMANENT", "UDHAAR", id, "Permanently deleted");
        return ok;
    }

    public ArrayList<String[]> getAllUdhaar() {
        ArrayList<String[]> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT * FROM " + TABLE_UDHAAR + " WHERE is_deleted=0 ORDER BY id DESC",
                null);

        if (cursor.moveToFirst()) {
            do {
                list.add(new String[]{
                        String.valueOf(cursor.getInt(0)),
                        cursor.getString(1),
                        cursor.getString(2),
                        cursor.getString(3),
                        String.valueOf(cursor.getDouble(4)),
                        String.valueOf(cursor.getDouble(5)),
                        String.valueOf(cursor.getDouble(6)),
                        cursor.getString(7),
                        cursor.getString(9)
                });
            } while (cursor.moveToNext());
        }
        cursor.close();
        return list;
    }

    public ArrayList<String[]> getDeletedUdhaar() {
        ArrayList<String[]> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT * FROM " + TABLE_UDHAAR + " WHERE is_deleted=1 ORDER BY id DESC",
                null);

        if (cursor.moveToFirst()) {
            do {
                list.add(new String[]{
                        String.valueOf(cursor.getInt(0)),
                        cursor.getString(1),
                        cursor.getString(2),
                        cursor.getString(3),
                        String.valueOf(cursor.getDouble(4)),
                        String.valueOf(cursor.getDouble(5)),
                        String.valueOf(cursor.getDouble(6)),
                        cursor.getString(7),
                        cursor.getString(9)
                });
            } while (cursor.moveToNext());
        }
        cursor.close();
        return list;
    }

    public double getTotalRemainingUdhaar() {
        double total = 0;
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT SUM(remaining_amount) FROM " + TABLE_UDHAAR + " WHERE is_deleted=0",
                null);
        if (cursor.moveToFirst()) {
            total = cursor.getDouble(0);
        }
        cursor.close();
        return total;
    }

    // ==================== OFFLINE JSON BACKUP & RESTORE ====================

    public String exportBackupJson() {
        SQLiteDatabase db = this.getReadableDatabase();
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"db_version\": ").append(DB_VERSION).append(",\n");
        sb.append("  \"exported_at\": \"").append(escapeJson(getCurrentDateTime())).append("\",\n");

        sb.append("  \"transactions\": [");
        Cursor tc = db.rawQuery("SELECT id, title, amount, category, type, cylinders, date, is_deleted, deleted_at FROM " + TABLE_TRANS, null);
        boolean first = true;
        if (tc.moveToFirst()) {
            do {
                if (!first) sb.append(",");
                first = false;
                sb.append("\n    {\"id\":").append(tc.getInt(0))
                        .append(",\"title\":\"").append(escapeJson(tc.getString(1)))
                        .append("\",\"amount\":").append(tc.getDouble(2))
                        .append(",\"category\":\"").append(escapeJson(tc.getString(3)))
                        .append("\",\"type\":\"").append(escapeJson(tc.getString(4)))
                        .append("\",\"cylinders\":").append(tc.getInt(5))
                        .append(",\"date\":\"").append(escapeJson(tc.getString(6)))
                        .append("\",\"is_deleted\":").append(tc.getInt(7))
                        .append(",\"deleted_at\":\"").append(escapeJson(tc.getString(8))).append("\"}");
            } while (tc.moveToNext());
        }
        tc.close();
        sb.append("\n  ],\n");

        sb.append("  \"udhaar\": [");
        Cursor uc = db.rawQuery("SELECT id, customer_name, phone, detail, total_amount, paid_amount, remaining_amount, date, is_deleted, deleted_at FROM " + TABLE_UDHAAR, null);
        first = true;
        if (uc.moveToFirst()) {
            do {
                if (!first) sb.append(",");
                first = false;
                sb.append("\n    {\"id\":").append(uc.getInt(0))
                        .append(",\"customer_name\":\"").append(escapeJson(uc.getString(1)))
                        .append("\",\"phone\":\"").append(escapeJson(uc.getString(2)))
                        .append("\",\"detail\":\"").append(escapeJson(uc.getString(3)))
                        .append("\",\"total_amount\":").append(uc.getDouble(4))
                        .append(",\"paid_amount\":").append(uc.getDouble(5))
                        .append(",\"remaining_amount\":").append(uc.getDouble(6))
                        .append(",\"date\":\"").append(escapeJson(uc.getString(7)))
                        .append("\",\"is_deleted\":").append(uc.getInt(8))
                        .append(",\"deleted_at\":\"").append(escapeJson(uc.getString(9))).append("\"}");
            } while (uc.moveToNext());
        }
        uc.close();
        sb.append("\n  ]\n}");
        return sb.toString();
    }

    public boolean importBackupJson(String jsonText) {
        try {
            org.json.JSONObject root = new org.json.JSONObject(jsonText);
            org.json.JSONArray transArr = root.optJSONArray("transactions");
            org.json.JSONArray udhaarArr = root.optJSONArray("udhaar");

            SQLiteDatabase db = this.getWritableDatabase();
            db.beginTransaction();
            try {
                db.delete(TABLE_TRANS, null, null);
                db.delete(TABLE_UDHAAR, null, null);

                if (transArr != null) {
                    for (int i = 0; i < transArr.length(); i++) {
                        org.json.JSONObject o = transArr.getJSONObject(i);
                        ContentValues cv = new ContentValues();
                        cv.put("title", o.optString("title", ""));
                        cv.put("amount", o.optDouble("amount", 0));
                        cv.put("category", o.optString("category", ""));
                        cv.put("type", o.optString("type", "Expense"));
                        cv.put("cylinders", o.optInt("cylinders", 0));
                        cv.put("date", o.optString("date", getCurrentDateTime()));
                        cv.put("is_deleted", o.optInt("is_deleted", 0));
                        String delAt = o.optString("deleted_at", "");
                        if (delAt.isEmpty()) cv.putNull("deleted_at");
                        else cv.put("deleted_at", delAt);
                        db.insert(TABLE_TRANS, null, cv);
                    }
                }

                if (udhaarArr != null) {
                    for (int i = 0; i < udhaarArr.length(); i++) {
                        org.json.JSONObject o = udhaarArr.getJSONObject(i);
                        ContentValues cv = new ContentValues();
                        cv.put("customer_name", o.optString("customer_name", ""));
                        cv.put("phone", o.optString("phone", ""));
                        cv.put("detail", o.optString("detail", ""));
                        cv.put("total_amount", o.optDouble("total_amount", 0));
                        cv.put("paid_amount", o.optDouble("paid_amount", 0));
                        cv.put("remaining_amount", o.optDouble("remaining_amount", 0));
                        cv.put("date", o.optString("date", getCurrentDateTime()));
                        cv.put("is_deleted", o.optInt("is_deleted", 0));
                        String delAt = o.optString("deleted_at", "");
                        if (delAt.isEmpty()) cv.putNull("deleted_at");
                        else cv.put("deleted_at", delAt);
                        db.insert(TABLE_UDHAAR, null, cv);
                    }
                }

                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
            setMeta("last_restore_at", getCurrentDateTime());
            logAudit("RESTORE_BACKUP", "DATABASE", 0, "Restored from JSON backup");
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }
}
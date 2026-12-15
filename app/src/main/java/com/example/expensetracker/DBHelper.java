package com.example.expensetracker;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;

public class DBHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "expense.db";
    private static final int DB_VERSION = 1;

    public DBHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE expenses (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "title TEXT, " +
                "amount REAL, " +
                "category TEXT, " +
                "date TEXT)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS expenses");
        onCreate(db);
    }

    public void addExpense(String title, double amount, String category, String date) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("title", title);
        cv.put("amount", amount);
        cv.put("category", category);
        cv.put("date", date);
        db.insert("expenses", null, cv);
    }

    public void deleteExpense(int id) {
        getWritableDatabase().delete("expenses", "id=?", new String[]{String.valueOf(id)});
    }

    public ArrayList<String[]> getAllExpenses() {
        ArrayList<String[]> list = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT * FROM expenses ORDER BY id DESC", null);
        while (c.moveToNext()) {
            list.add(new String[]{
                    c.getString(0), c.getString(1), c.getString(2),
                    c.getString(3), c.getString(4)});
        }
        c.close();
        return list;
    }

    public double getTotal() {
        Cursor c = getReadableDatabase().rawQuery("SELECT SUM(amount) FROM expenses", null);
        double total = 0;
        if (c.moveToFirst()) total = c.getDouble(0);
        c.close();
        return total;
    }
}
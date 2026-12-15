package com.example.expensetracker;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    DBHelper db;
    ListView listView;
    TextView tvTotal;
    ArrayList<String[]> data;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        db = new DBHelper(this);
        listView = findViewById(R.id.listView);
        tvTotal = findViewById(R.id.tvTotal);
        Button btnAdd = findViewById(R.id.btnAdd);

        btnAdd.setOnClickListener(v -> showAddDialog());

        listView.setOnItemLongClickListener((parent, view, position, id) -> {
            new AlertDialog.Builder(this)
                    .setTitle("Delete?")
                    .setMessage("Kya aap yeh expense delete karna chahte hain?")
                    .setPositiveButton("Yes", (d, w) -> {
                        db.deleteExpense(Integer.parseInt(data.get(position)[0]));
                        loadData();
                    })
                    .setNegativeButton("No", null)
                    .show();
            return true;
        });

        loadData();
    }

    private void showAddDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_add, null);
        EditText etTitle = view.findViewById(R.id.etTitle);
        EditText etAmount = view.findViewById(R.id.etAmount);
        EditText etCategory = view.findViewById(R.id.etCategory);

        new AlertDialog.Builder(this)
                .setTitle("New Expense")
                .setView(view)
                .setPositiveButton("Save", (d, w) -> {
                    String title = etTitle.getText().toString().trim();
                    String amt = etAmount.getText().toString().trim();
                    String cat = etCategory.getText().toString().trim();

                    if (title.isEmpty() || amt.isEmpty()) {
                        Toast.makeText(this, "Title aur amount zaroori hain", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String date = new SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(new Date());
                    db.addExpense(title, Double.parseDouble(amt), cat, date);
                    loadData();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void loadData() {
        data = db.getAllExpenses();
        ArrayList<String> display = new ArrayList<>();
        for (String[] row : data) {
            display.add(row[1] + "  -  Rs " + row[2] + "\n" + row[3] + "  |  " + row[4]);
        }
        listView.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, display));
        tvTotal.setText("Total: Rs " + db.getTotal());
    }
}
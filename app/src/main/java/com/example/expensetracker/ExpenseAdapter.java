package com.example.expensetracker;

import android.graphics.Color;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class ExpenseAdapter extends RecyclerView.Adapter<ExpenseAdapter.ViewHolder> {

    public interface OnItemClickListener {
        void onItemClick(String[] item);
        void onItemLongClick(String[] item);
    }

    private final ArrayList<String[]> items;
    private final boolean isUdhaar;
    private final boolean isUrdu;
    private final OnItemClickListener listener;
    private final DecimalFormat moneyFormat = new DecimalFormat("#,##0.##");

    public ExpenseAdapter(ArrayList<String[]> items, boolean isUdhaar, boolean isUrdu, OnItemClickListener listener) {
        this.items = items != null ? items : new ArrayList<>();
        this.isUdhaar = isUdhaar;
        this.isUrdu = isUrdu;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_row, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        String[] row = items.get(position);

        if (isUdhaar) {
            String name = safe(row, 1);
            String phone = safe(row, 2);
            String detail = safe(row, 3);
            double total = parseDouble(safe(row, 4));
            double paid = parseDouble(safe(row, 5));
            double remaining = parseDouble(safe(row, 6));
            String date = safe(row, 7);

            int daysOld = getDaysOld(date);
            String overdueBadge = (remaining > 0 && daysOld >= 7) ? "  ⏰ " + daysOld + "d" : "";

            holder.tvTitle.setText("🔵 " + name + overdueBadge);
            holder.tvTitle.setTextColor(Color.parseColor("#1565C0"));

            String sub = (detail.isEmpty() ? "" : detail + " • ")
                    + (phone.isEmpty() ? "" : phone + " • ")
                    + date
                    + (remaining > 0 ? (isUrdu ? " • وصولی کے لیے دبا دیں" : " • Tap for Wasooli") : "");
            holder.tvSubtitle.setText(sub);

            if (remaining > 0) {
                holder.tvAmount.setText((isUrdu ? "باقی: Rs " : "Baqi: Rs ") + moneyFormat.format(remaining));
                holder.tvAmount.setTextColor(Color.parseColor("#C62828"));
            } else {
                holder.tvAmount.setText(isUrdu ? "✅ کلیئر" : "✅ Paid");
                holder.tvAmount.setTextColor(Color.parseColor("#2E7D32"));
            }

            holder.tvExtra.setText((isUrdu ? "کل: Rs " : "Total: Rs ") + moneyFormat.format(total)
                    + " | " + (isUrdu ? "وصول: Rs " : "Paid: Rs ") + moneyFormat.format(paid));
        } else {
            String title = safe(row, 1);
            double amount = parseDouble(safe(row, 2));
            String category = safe(row, 3);
            String type = safe(row, 4);
            int cylinders = (int) parseDouble(safe(row, 5));
            String date = safe(row, 6);

            boolean isIncome = "Income".equalsIgnoreCase(type);
            holder.tvTitle.setText((isIncome ? "🟢 " : "🟠 ") + title);
            holder.tvTitle.setTextColor(isIncome ? Color.parseColor("#1B5E20") : Color.parseColor("#E65100"));

            String cylText = cylinders > 0 ? ((isUrdu ? " • " + cylinders + " سلنڈر" : " • " + cylinders + " cyl")) : "";
            holder.tvSubtitle.setText(category + cylText + " • " + date);

            holder.tvAmount.setText((isIncome ? "+ Rs " : "- Rs ") + moneyFormat.format(amount));
            holder.tvAmount.setTextColor(isIncome ? Color.parseColor("#2E7D32") : Color.parseColor("#C62828"));

            holder.tvExtra.setText(isIncome
                    ? (isUrdu ? "فروخت (SALE)" : "SALE")
                    : (isUrdu ? "خرید (BUY)" : "BUY"));
        }

        holder.tvAmount.setTypeface(holder.tvAmount.getTypeface(), Typeface.BOLD);

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onItemClick(row);
        });
        holder.itemView.setOnLongClickListener(v -> {
            if (listener != null) {
                listener.onItemLongClick(row);
                return true;
            }
            return false;
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    private String safe(String[] arr, int idx) {
        if (arr == null || idx < 0 || idx >= arr.length || arr[idx] == null) return "";
        return arr[idx].trim();
    }

    private double parseDouble(String s) {
        try {
            return Double.parseDouble(s.replace(",", "").trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private int getDaysOld(String dateStr) {
        if (dateStr.isEmpty()) return 0;
        try {
            String part = dateStr.length() >= 10 ? dateStr.substring(0, 10) : dateStr;
            SimpleDateFormat sdf = new SimpleDateFormat("dd-MM-yyyy", Locale.getDefault());
            Date d = sdf.parse(part);
            if (d == null) return 0;
            return (int) TimeUnit.MILLISECONDS.toDays(Math.max(0, System.currentTimeMillis() - d.getTime()));
        } catch (Exception e) {
            return 0;
        }
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvTitle, tvSubtitle, tvAmount, tvExtra;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvTitle);
            tvSubtitle = itemView.findViewById(R.id.tvSubtitle);
            tvAmount = itemView.findViewById(R.id.tvAmount);
            tvExtra = itemView.findViewById(R.id.tvExtra);
        }
    }
}
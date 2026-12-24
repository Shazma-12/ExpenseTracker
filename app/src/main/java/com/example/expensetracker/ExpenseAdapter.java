package com.example.expensetracker;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;

public class ExpenseAdapter extends RecyclerView.Adapter<ExpenseAdapter.ViewHolder> {

    public interface OnItemClickListener {
        void onItemClick(String[] item);
        void onItemLongClick(String[] item);
    }

    private final ArrayList<String[]> list;
    private final OnItemClickListener listener;
    private final boolean isUdhaarMode;
    private final boolean isUrdu;

    public ExpenseAdapter(ArrayList<String[]> list, boolean isUdhaarMode, boolean isUrdu, OnItemClickListener listener) {
        this.list = list;
        this.isUdhaarMode = isUdhaarMode;
        this.isUrdu = isUrdu;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_expense, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        String[] item = list.get(position);

        if (isUdhaarMode) {
            // Udhaar item: [0]=id, [1]=name, [2]=phone, [3]=detail, [4]=total, [5]=paid, [6]=remaining, [7]=date
            double remaining = Double.parseDouble(item[6]);
            holder.tvTitle.setText(item[1] + (item[3].isEmpty() ? "" : " (" + item[3] + ")"));
            String subText = isUrdu
                    ? "کل: " + item[4] + " | وصول: " + item[5] + " | " + item[7]
                    : "Total: " + item[4] + " | Paid: " + item[5] + " | " + item[7];
            holder.tvCategoryDate.setText(subText);

            if (remaining > 0) {
                holder.tvAmount.setText((isUrdu ? "بقایا: Rs " : "Due: Rs ") + item[6]);
                holder.tvAmount.setTextColor(Color.parseColor("#C62828"));
            } else {
                holder.tvAmount.setText(isUrdu ? "مکمل ادا ✓" : "Paid ✓");
                holder.tvAmount.setTextColor(Color.parseColor("#2E7D32"));
            }
        } else {
            // Transaction item: [0]=id, [1]=title, [2]=amount, [3]=category, [4]=type, [5]=cylinders, [6]=date
            String cylInfo = (!item[5].equals("0")) ? (" | " + item[5] + (isUrdu ? " سلنڈر" : " cyl")) : "";
            holder.tvTitle.setText(item[1]);
            holder.tvCategoryDate.setText(item[3] + cylInfo + " • " + item[6]);

            if ("Income".equalsIgnoreCase(item[4])) {
                holder.tvAmount.setText("+ Rs " + item[2]);
                holder.tvAmount.setTextColor(Color.parseColor("#2E7D32"));
            } else {
                holder.tvAmount.setText("- Rs " + item[2]);
                holder.tvAmount.setTextColor(Color.parseColor("#C62828"));
            }
        }

        holder.itemView.setOnClickListener(v -> listener.onItemClick(item));
        holder.itemView.setOnLongClickListener(v -> {
            listener.onItemLongClick(item);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return list.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvTitle, tvCategoryDate, tvAmount;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvTitle);
            tvCategoryDate = itemView.findViewById(R.id.tvCategoryDate);
            tvAmount = itemView.findViewById(R.id.tvAmount);
        }
    }
}
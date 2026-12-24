package com.example.expensetracker;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.core.content.FileProvider;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class OfflineReportHelper {

    public static String timestampForFile() {
        return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
    }

    public static boolean writeTextToUri(Context context, Uri uri, String content) {
        try (OutputStream os = context.getContentResolver().openOutputStream(uri)) {
            if (os == null) return false;
            os.write(content.getBytes(StandardCharsets.UTF_8));
            os.flush();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static String readTextFromUri(Context context, Uri uri) {
        StringBuilder sb = new StringBuilder();
        try (InputStream is = context.getContentResolver().openInputStream(uri);
             BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            if (is == null) return null;
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    // Automatic pre-restore safety snapshot inside app private storage
    public static File createSafetyBackup(Context context, DBHelper dbHelper) {
        try {
            File dir = new File(context.getFilesDir(), "backups");
            if (!dir.exists() && !dir.mkdirs()) return null;
            File out = new File(dir, "pre_restore_" + timestampForFile() + ".json");
            String json = dbHelper.exportBackupJson();
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(json.getBytes(StandardCharsets.UTF_8));
                fos.flush();
            }
            dbHelper.setMeta("last_safety_backup", out.getAbsolutePath());
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    // Offline CSV export for Excel / Accountant
    public static File exportTransactionsCsv(Context context, DBHelper dbHelper) {
        ArrayList<String[]> rows = dbHelper.getAllTransactions("ALL");
        StringBuilder csv = new StringBuilder();
        csv.append("ID,Title,Amount,Category,Type,Cylinders,Date\n");

        for (String[] r : rows) {
            csv.append(csvEscape(r[0])).append(',')
                    .append(csvEscape(r[1])).append(',')
                    .append(csvEscape(r[2])).append(',')
                    .append(csvEscape(r[3])).append(',')
                    .append(csvEscape(r[4])).append(',')
                    .append(csvEscape(r[5])).append(',')
                    .append(csvEscape(r[6])).append('\n');
        }

        try {
            File dir = new File(context.getCacheDir(), "exports");
            if (!dir.exists() && !dir.mkdirs()) return null;
            File file = new File(dir, "SmartKhata_Transactions_" + timestampForFile() + ".csv");
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(csv.toString().getBytes(StandardCharsets.UTF_8));
                fos.flush();
            }
            return file;
        } catch (Exception e) {
            return null;
        }
    }

    public static void shareFile(Context context, File file, String mimeType) {
        if (file == null || !file.exists()) return;
        Uri uri = FileProvider.getUriForFile(
                context,
                context.getPackageName() + ".fileprovider",
                file
        );
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType(mimeType);
        intent.putExtra(Intent.EXTRA_STREAM, uri);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        context.startActivity(Intent.createChooser(intent, "Share Report"));
    }

    private static String csvEscape(String val) {
        if (val == null) return "\"\"";
        String escaped = val.replace("\"", "\"\"");
        return "\"" + escaped + "\"";
    }
}
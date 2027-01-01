package com.example.expensetracker;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class VoiceEntryHelper {

    public static class ParsedEntry {
        public String type = "SALE"; // BUY or SALE
        public double kg = 0;
        public double ratePerKg = 0;
        public double total = 0;
        public double paid = 0;
        public String partyName = "";
        public String phone = "";
    }

    public static ParsedEntry parse(String rawText) {
        ParsedEntry entry = new ParsedEntry();
        if (rawText == null) return entry;

        String text = rawText.toLowerCase(Locale.ROOT)
                .replace("کلو", " kg ")
                .replace("kilo", " kg ")
                .replace("ریٹ", " rate ")
                .replace("ٹوٹل", " total ")
                .replace("دے دیے", " paid ")
                .replace("دتے", " paid ")
                .replace("ditte", " paid ")
                .replace("لئی", " buy ")
                .replace("خریدی", " buy ")
                .replace("layi", " buy ")
                .replace("ویچی", " sale ")
                .replace("بیچی", " sale ")
                .replace("vechi", " sale ");

        if (text.contains("buy") || text.contains("khareed")) {
            entry.type = "BUY";
        }

        entry.kg = extractNumber(text, "(?:kg|kilo)");
        entry.ratePerKg = extractNumber(text, "(?:rate|hisab|nal)");
        entry.total = extractNumber(text, "(?:total|kul)");
        entry.paid = extractNumber(text, "(?:paid|diya|ditte)");
        entry.phone = extractPhone(text);

        if (entry.total == 0 && entry.kg > 0 && entry.ratePerKg > 0) {
            entry.total = entry.kg * entry.ratePerKg;
        }
        return entry;
    }

    private static double extractNumber(String text, String keywordRegex) {
        Matcher m1 = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*" + keywordRegex).matcher(text);
        if (m1.find()) return Double.parseDouble(m1.group(1));

        Matcher m2 = Pattern.compile(keywordRegex + "\\s*(\\d+(?:\\.\\d+)?)").matcher(text);
        if (m2.find()) return Double.parseDouble(m2.group(1));

        return 0;
    }

    private static String extractPhone(String text) {
        Matcher m = Pattern.compile("(03\\d{9}|\\+923\\d{9})").matcher(text.replaceAll("[\\s-]", ""));
        return m.find() ? m.group(1) : "";
    }
}

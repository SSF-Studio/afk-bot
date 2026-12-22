package io.github.santiagocst.afkbot;

import java.util.Locale;

public final class Mentions {
    private Mentions() { }

    public static boolean matches(String message, String ownName, String extraWords) {
        String text = message.replaceAll("§.", "").toLowerCase(Locale.ROOT);
        if (contains(text, ownName)) {
            return true;
        }
        for (String word : extraWords.split(",")) {
            if (contains(text, word)) {
                return true;
            }
        }
        return false;
    }

    private static boolean contains(String text, String word) {
        String wanted = word.strip().toLowerCase(Locale.ROOT);
        if (wanted.isEmpty()) {
            return false;
        }
        for (int at = text.indexOf(wanted); at >= 0; at = text.indexOf(wanted, at + 1)) {
            int end = at + wanted.length();
            boolean startsClean = !isWord(wanted.charAt(0)) || at == 0 || !isWord(text.charAt(at - 1));
            boolean endsClean = !isWord(wanted.charAt(wanted.length() - 1)) || end == text.length()
                    || !isWord(text.charAt(end));
            if (startsClean && endsClean) {
                return true;
            }
        }
        return false;
    }

    private static boolean isWord(char character) {
        return Character.isLetterOrDigit(character) || character == '_';
    }
}

package util;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.regex.Pattern;

/** 月次画面・CSV共通の正規化と検証。既存マスタ画面の入力仕様には影響させない。 */
public final class MonthlyInput {
    private static final Pattern INVALID = Pattern.compile("[<>\"'`\\\\;&|\\p{Cntrl}]");
    private MonthlyInput() { }

    /** 全角英数字・記号・空白とカタカナを統一する。不正文字を黙って削除せずエラーにする。 */
    public static String text(String value, int maxLength) {
        StringBuilder out = new StringBuilder();
        for (char c : (value == null ? "" : value).toCharArray()) {
            out.append(c == '\u3000' ? ' ' : c >= '\uFF01' && c <= '\uFF5E' ? (char)(c - 0xFEE0) : c);
        }
        String result = FormValueNormalizer.toHalfWidthKatakana(out.toString()).trim().replaceAll(" +", " ");
        if (result.length() > maxLength || INVALID.matcher(result).find()
                || result.codePoints().anyMatch(c -> Character.isSupplementaryCodePoint(c))) {
            throw new IllegalArgumentException("入力値に使用できない文字があるか、文字数が上限を超えています。");
        }
        return result;
    }

    /** DB値の照合専用。表示時のHTMLエスケープとは役割を分ける。 */
    public static String key(String value) {
        return FormValueNormalizer.normalize(value);
    }

    /** 原本の可動率品番照合は空白・ハイフン・英字大小を吸収する。通常検索は完全一致。 */
    public static String partKey(String value) {
        return key(value).toUpperCase(java.util.Locale.ROOT).replace(" ", "").replaceAll("[-‐―]", "");
    }

    /** 月はYYYY-MM形式で厳密に検証し、存在しない年月や日付繰上がりを拒否する。 */
    public static YearMonth month(String value) {
        String s = text(value, 7);
        if (!s.matches("20[0-9]{2}-[0-9]{2}")) throw new IllegalArgumentException("対象月は2000～2099年の年月で指定してください。");
        try { return YearMonth.parse(s); }
        catch (java.time.DateTimeException e) { throw new IllegalArgumentException("対象月が正しくありません。"); }
    }

    /** 開始・終了日は月末を上限とする。空欄だけ既定値を使用する。 */
    public static int day(String value, int defaultDay, YearMonth month) {
        String s = text(value, 2);
        if (s.isEmpty()) return defaultDay;
        if (!s.matches("[0-9]{1,2}")) throw new IllegalArgumentException("日は半角数字で入力してください。");
        int d = Integer.parseInt(s);
        if (d < 1 || d > month.lengthOfMonth()) throw new IllegalArgumentException("対象月に存在しない日が指定されています。");
        return d;
    }

    /** 備考中のyyyy/m/dなどを厳密に読み、日付以外の備考なら作業実績日へ戻す。 */
    public static LocalDate productionDate(String note, LocalDate fallback) {
        var match = Pattern.compile("([0-9]{4})[/.-]([0-9]{1,2})[/.-]([0-9]{1,2})").matcher(key(note));
        if (match.find()) {
            try { return LocalDate.of(Integer.parseInt(match.group(1)), Integer.parseInt(match.group(2)), Integer.parseInt(match.group(3))); }
            catch (java.time.DateTimeException e) { return fallback; }
        }
        return fallback;
    }

    /** JSPへDB値・入力値を再表示する際の共通HTMLエスケープ。 */
    public static String html(Object value) {
        return value == null ? "" : value.toString().replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
}

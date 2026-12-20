package service;

import java.util.Set;

/** 業務区分と日報取得元の対応を一元管理し、画面・CSV・機械計画の範囲を揃える。 */
public final class ProductionGroup {
    private ProductionGroup() {
    }

    /** 未指定は統合。未定義値を全件検索へ置き換えず、入力エラーにする。 */
    public static String validate(String group) {
        if (group == null || group.isEmpty())
            return "all";
        if (!Set.of("all", "rubber", "resin").contains(group)) {
            throw new IllegalArgumentException("所属区分が正しくありません。");
        }
        return group;
    }

    /** SQLの識別子には入力値を使用せず、既存DAOの固定取得元のみを許可する。 */
    public static boolean includes(String group, String source) {
        validate(group);
        // 参照アプリと同じ通常の条件分岐で、所属区分と日報の対応を明示する。
        if ("rubber".equals(group)) {
            return Set.of("moldingG", "finishing").contains(source);
        }
        if ("resin".equals(group)) {
            return Set.of("molding", "assembly").contains(source);
        }
        return Set.of("molding", "moldingG", "finishing", "assembly").contains(source);
    }
}

package me.bokan.perocasino.tasks;

/**
 * 利息の次回時刻。遅延分を一気に連打しない（今から INTERVAL 後）。
 */
public final class LoanInterestSchedule {

    public static final long INTERVAL_MS = 5 * 60 * 1000L;

    private LoanInterestSchedule() {}

    public static long nextAfterApply(long nowMillis) {
        return nowMillis + INTERVAL_MS;
    }

    /**
     * 利息適用すべきか。過去期限は due。nextInterest==0（タイマー未設定）は due ではなく、
     * 呼び出し側が今から INTERVAL 後に予約する。debt==0 の判定も呼び出し側。
     */
    public static boolean isInterestDue(long nextInterestMillis, long nowMillis) {
        if (nextInterestMillis == 0L) {
            return false;
        }
        return nowMillis >= nextInterestMillis;
    }
}

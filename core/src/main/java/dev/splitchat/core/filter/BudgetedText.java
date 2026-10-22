package dev.splitchat.core.filter;

/**
 * Read-only view of a String that throws {@link Exceeded} after a fixed number of charAt calls,
 * so a catastrophically backtracking regex gives up instead of freezing the game.
 * Use a fresh instance per match.
 */
final class BudgetedText implements CharSequence {
    static final int BUDGET = 1_000_000;

    /** Thrown when the budget runs out. Stackless and shared: it carries no per-call state. */
    static final class Exceeded extends RuntimeException {
        private Exceeded() {
            super("regex step budget exceeded", null, false, false);
        }
    }

    private static final Exceeded EXCEEDED = new Exceeded();

    private final String text;
    private int left = BUDGET;

    BudgetedText(String text) {
        this.text = text;
    }

    @Override
    public char charAt(int index) {
        if (--left < 0) throw EXCEEDED;
        return text.charAt(index);
    }

    @Override
    public int length() {
        return text.length();
    }

    @Override
    public CharSequence subSequence(int start, int end) {
        return text.subSequence(start, end);
    }

    @Override
    public String toString() {
        return text;
    }
}

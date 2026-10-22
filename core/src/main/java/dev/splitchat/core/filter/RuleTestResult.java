package dev.splitchat.core.filter;

import java.util.List;

/** Result of testing one Rule against one message in the Rule editor's live tester. */
public record RuleTestResult(boolean matched, List<ConditionResult> conditions, List<RuleError> errors) {

    /** @param detail short explanation, e.g. the matched regex group 0, or why it failed */
    public record ConditionResult(int index, boolean passed, String detail) {}
}

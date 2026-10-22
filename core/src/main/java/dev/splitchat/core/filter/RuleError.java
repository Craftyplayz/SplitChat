package dev.splitchat.core.filter;

/**
 * A validation problem in one Rule.
 *
 * @param ruleId         the Rule's id
 * @param conditionIndex index into Rule.conditions, or -1 if the problem is on the Rule itself
 * @param message        human-readable, shown in the Rule editor
 */
public record RuleError(String ruleId, int conditionIndex, String message) {}

package dev.splitchat.core.filter;

/**
 * Result of evaluating all Rules against one message.
 *
 * @param route         final Route (first matching Rule, else the Default route)
 * @param modifiers     merged Modifiers from all matching Rules up to and including the Stop here one
 * @param matchedRuleId id of the Rule that set the Route, or null if the Default route applied
 */
public record Decision(Route route, Modifiers modifiers, String matchedRuleId) {}

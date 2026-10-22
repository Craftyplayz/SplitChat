package dev.splitchat.core.filter;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A named, ordered set of conditions plus the Route (action) to apply when they match. */
public class Rule {
    public String id = UUID.randomUUID().toString();
    public String name = "New rule";
    public boolean enabled = true;
    public MatchMode match = MatchMode.ALL;
    public List<Condition> conditions = new ArrayList<>();
    public Route action = Route.SECONDARY;
    public boolean stopHere = true;
    public Modifiers modifiers = Modifiers.NONE;
}

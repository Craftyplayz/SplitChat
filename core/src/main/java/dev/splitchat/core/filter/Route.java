package dev.splitchat.core.filter;

/** Where one incoming message is shown. See GLOSSARY.md. */
public enum Route {
    MAIN, SECONDARY, BOTH, HIDE;

    public boolean showsInMain() {
        return this == MAIN || this == BOTH;
    }

    public boolean showsInSecondary() {
        return this == SECONDARY || this == BOTH;
    }
}

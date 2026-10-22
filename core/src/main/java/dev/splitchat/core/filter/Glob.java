package dev.splitchat.core.filter;

import java.util.regex.Pattern;

/**
 * Case-insensitive server-address glob: {@code *} = any run of characters, {@code ?} = one character.
 * A glob without a colon ignores a trailing ":port" on the address.
 */
final class Glob {
    private final Pattern pattern;
    private final boolean hasColon;

    Glob(String glob) {
        StringBuilder re = new StringBuilder();
        StringBuilder literal = new StringBuilder();
        for (char c : glob.toCharArray()) {
            if (c == '*' || c == '?') {
                if (!literal.isEmpty()) re.append(Pattern.quote(literal.toString()));
                literal.setLength(0);
                re.append(c == '*' ? ".*" : ".");
            } else {
                literal.append(c);
            }
        }
        if (!literal.isEmpty()) re.append(Pattern.quote(literal.toString()));
        pattern = Pattern.compile(re.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.DOTALL);
        hasColon = glob.indexOf(':') >= 0;
    }

    boolean matches(String address) {
        if (address == null) return false;
        if (!hasColon) address = stripPort(address);
        return pattern.matcher(address).matches();
    }

    private static String stripPort(String address) {
        int colon = address.lastIndexOf(':');
        if (colon < 0 || colon == address.length() - 1) return address;
        for (int i = colon + 1; i < address.length(); i++) {
            if (!Character.isDigit(address.charAt(i))) return address;
        }
        return address.substring(0, colon);
    }
}

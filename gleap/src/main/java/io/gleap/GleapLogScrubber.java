package io.gleap;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Masks credentials in console log text: private keys, url userinfo and secret url parameters,
 * Authorization / Cookie values, secret key-value pairs, JWTs and Bearer / Basic tokens. The
 * same rules as every Gleap SDK; each pattern runs in linear time.
 */
final class GleapLogScrubber {
    private static final String REDACTED = GleapNetworkLogSanitizer.REDACTED;
    private static final String SECRET_KEYS = "api[_-]?key|api[_-]?token|access[_-]?token|id[_-]?token"
            + "|refresh[_-]?token|auth[_-]?token|session[_-]?token|csrf[_-]?token|xsrf[_-]?token"
            + "|security[_-]?token|client[_-]?secret|private[_-]?key|gleap-hash|gleap-grant"
            + "|x-file-session|passwd|password|secret";
    private static final String URL_PARAMS = "token|access_token|id_token|refresh_token|api_key|apikey"
            + "|password|secret|jwt|x-amz-security-token|x-amz-signature|sig";
    // "key": / key= / \"key\": and never a value that is only a literal (password: undefined is a useful hint).
    // Swift prints an optional as Optional("..."): the wrapper stays, the value in its quotes is masked.
    private static final String SEPARATOR = "(\\\\?[\"']?\\s*[:=]\\s*(?:Optional\\((?=\\\\?[\"']))?)"
            + "(?!\\\\?[\"']?(?:undefined|null|true|false|nil|none|nan)\\b)";
    private static final String QUOTED = "\"(?:\\\\.|[^\"\\\\\\r\\n])*\"?|'(?:\\\\.|[^'\\\\\\r\\n])*'?"
            + "|\\\\\"[^\"\\\\\\r\\n]*(?:\\\\\")?";
    private static final String BARE = "[^\\s\"'&,;}\\])\\[{\\\\]+";
    // "token" alone also names parser tokens and counts, and "Failed to get token: IOException" is no
    // credential: its value is masked from 6 characters with a digit, in quotes also from 16 characters
    // without one. An address stays readable.
    private static final String TOKEN_CHAR = "[A-Za-z0-9._~+/=:|%-]";
    private static final String LOOKS_LIKE_TOKEN = "(?!\\\\?[\"']?https?://)(?=\\\\?[\"']" + TOKEN_CHAR + "{16}"
            + "|\\\\?[\"']?(?=" + TOKEN_CHAR + "{6})" + TOKEN_CHAR + "{0,63}[0-9])";

    private static final Pattern PEM = Pattern.compile(
            "-----BEGIN [A-Z ]*PRIVATE KEY-----[\\s\\S]*?(?:-----END [A-Z ]*PRIVATE KEY-----|\\z)");
    private static final Pattern USERINFO = Pattern.compile("(://)[^\\s/?#@\"'\\\\]+@");
    private static final Pattern URL_PARAM = Pattern.compile(
            "([?&#](?:" + URL_PARAMS + ")=)[^&#\\s\"'<>\\\\]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern HEADER = Pattern.compile(
            "(authorization|cookie)" + SEPARATOR + "(" + QUOTED + "|\\[[^\\]\\r\\n]*\\]?|[^\\r\\n\"'}\\]\\[\\\\]+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern KEY_VALUE = Pattern.compile(
            "(" + SECRET_KEYS + ")" + SEPARATOR + "(" + QUOTED + "|" + BARE + ")", Pattern.CASE_INSENSITIVE);
    private static final Pattern TOKEN = Pattern.compile(
            "((?:^|[^A-Za-z0-9_-])token)" + SEPARATOR + LOOKS_LIKE_TOKEN + "(" + QUOTED + "|" + BARE + ")",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern JWT = Pattern.compile(
            "(^|[^A-Za-z0-9_-])eyJ[A-Za-z0-9_-]{4,}\\.eyJ[A-Za-z0-9_-]{4,}(?:\\.[A-Za-z0-9_-]*)?");
    private static final Pattern SCHEME = Pattern.compile(
            "\\b(Bearer|bearer|BEARER|Basic|basic|BASIC)(\\s+)(?=[A-Za-z.+/~-]*(?:[0-9_=]|[a-z][A-Z]))"
                    + "[A-Za-z0-9._~+/=-]{8,}");

    private GleapLogScrubber() {
    }

    static String scrub(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String result = PEM.matcher(text).replaceAll(REDACTED);
        result = USERINFO.matcher(result).replaceAll("$1***@");
        result = URL_PARAM.matcher(result).replaceAll("$1" + REDACTED);
        result = maskValues(HEADER, result);
        result = maskValues(KEY_VALUE, result);
        result = maskValues(TOKEN, result);
        result = JWT.matcher(result).replaceAll("$1" + REDACTED);
        return SCHEME.matcher(result).replaceAll("$1$2" + REDACTED);
    }

    // Keeps the key, the separator and the value's quotes.
    private static String maskValues(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        if (!matcher.find()) {
            return text;
        }
        StringBuilder out = new StringBuilder(text.length());
        int last = 0;
        do {
            String value = matcher.group(3);
            String quote = value.startsWith("\\\"") ? "\\\""
                    : value.startsWith("\"") || value.startsWith("'") ? value.substring(0, 1) : "";
            out.append(text, last, matcher.start())
                    .append(matcher.group(1)).append(matcher.group(2))
                    .append(quote).append(REDACTED).append(quote);
            last = matcher.end();
        } while (matcher.find());
        return out.append(text, last, text.length()).toString();
    }
}

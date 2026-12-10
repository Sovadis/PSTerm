package ua.kpi.trpz.psterm.client.highlight;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Розбиває рядок введення PowerShell на лексеми для підсвічування.
 * Пробіли лексемами не є; кожен інший символ належить рівно одній лексемі.
 */
public final class PowerShellLexer {

    private static final Set<String> KEYWORDS = Set.of(
            "if", "else", "elseif", "foreach", "for", "while", "do", "switch", "function", "param",
            "return", "break", "continue", "try", "catch", "finally", "throw", "begin", "process", "end", "in");

    private static final Pattern OPERATOR_WORD = Pattern.compile(
            "-(?:[ci]?(?:eq|ne|gt|ge|lt|le|like|notlike|match|notmatch|contains|notcontains|in|notin|replace|split|join)"
                    + "|and|or|xor|not|band|bor|bxor|bnot|shl|shr|is|isnot|as)",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern NUMBER = Pattern.compile(
            "(?:0[xX][0-9a-fA-F]+|\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)(?:[kKmMgGtTpP][bB])?");

    private static final String NUMBER_BOUNDARY = "|;(){}[],=<>&+*/%!\"'";
    private static final String WORD_END = "|;(){},&<>=\"'";
    private static final String OPERATOR_RUN = "|&;<>=!";

    private final String text;
    private final List<Token> tokens = new ArrayList<>();
    private int pos;
    private boolean commandPosition = true;
    private TokenKind previous = TokenKind.PLAIN;

    private PowerShellLexer(String text) {
        this.text = text;
    }

    /** Повертає лексеми рядка в порядку зростання позицій. */
    public static List<Token> tokenize(String line) {
        PowerShellLexer lexer = new PowerShellLexer(line);
        lexer.run();
        return lexer.tokens;
    }

    private void run() {
        while (skipWhitespace()) {
            int start = pos;
            TokenKind kind = scan();
            tokens.add(new Token(kind, start, pos));
            if (kind != TokenKind.COMMENT) {
                commandPosition = startsCommand(kind, text.substring(start, pos));
                previous = kind;
            }
        }
    }

    private boolean skipWhitespace() {
        while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
            if (text.charAt(pos) == '\n' || text.charAt(pos) == '\r') {
                commandPosition = true;
            }
            pos++;
        }
        return pos < text.length();
    }

    private static boolean startsCommand(TokenKind kind, String token) {
        return switch (kind) {
            case OPERATOR -> token.equals("$(") || token.chars().anyMatch(ch -> "|&;=!".indexOf(ch) >= 0);
            case PLAIN -> token.equals("(") || token.equals("{") || token.equals("}");
            default -> false;
        };
    }

    private TokenKind scan() {
        char c = text.charAt(pos);
        char next = peek(1);
        if (c == '#') {
            pos = text.length();
            return TokenKind.COMMENT;
        }
        if (c == '<' && next == '#') {
            return blockComment();
        }
        if (c == '\'' || c == '"') {
            return string(c);
        }
        if (c == '$') {
            return variable();
        }
        if (c == '@') {
            return splat();
        }
        if (c == '[') {
            return bracket();
        }
        if (c == '-') {
            return dash();
        }
        if (Character.isDigit(c) && numberEnd(pos) > 0) {
            pos = numberEnd(pos);
            return TokenKind.NUMBER;
        }
        if (c == '.' && next == '.' && "$(-0123456789".indexOf(peek(2)) >= 0) {
            pos += 2;
            return TokenKind.OPERATOR;
        }
        if ("()}{]".indexOf(c) >= 0) {
            pos++;
            return TokenKind.PLAIN;
        }
        if (isOperatorStart(c, next)) {
            return operator(c);
        }
        return word();
    }

    private boolean isOperatorStart(char c, char next) {
        if ("|&;<>=,!".indexOf(c) >= 0) {
            return true;
        }
        if ("+*/%".indexOf(c) < 0 || (c == '%' && commandPosition)) {
            return false;
        }
        return next == 0 || Character.isWhitespace(next) || Character.isDigit(next)
                || "$(\"'=+*/%".indexOf(next) >= 0;
    }

    private TokenKind operator(char first) {
        pos++;
        while (pos < text.length() && continuesOperator(first, text.charAt(pos))) {
            pos++;
        }
        return TokenKind.OPERATOR;
    }

    private static boolean continuesOperator(char first, char c) {
        if (first == ',') {
            return false;
        }
        if (OPERATOR_RUN.indexOf(first) >= 0) {
            return OPERATOR_RUN.indexOf(c) >= 0;
        }
        return c == first || c == '=';
    }

    private TokenKind blockComment() {
        int close = text.indexOf("#>", pos + 2);
        pos = close < 0 ? text.length() : close + 2;
        return TokenKind.COMMENT;
    }

    private TokenKind string(char quote) {
        int i = pos + 1;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '`' && quote == '"') {
                i += 2;
            } else if (c == quote && i + 1 < text.length() && text.charAt(i + 1) == quote) {
                i += 2;
            } else if (c == quote) {
                i++;
                break;
            } else {
                i++;
            }
        }
        pos = Math.min(i, text.length());
        return TokenKind.STRING;
    }

    private TokenKind variable() {
        char next = peek(1);
        if (next == '(') {
            pos += 2;
            return TokenKind.OPERATOR;
        }
        if (next == '{') {
            int close = text.indexOf('}', pos + 2);
            pos = close < 0 ? text.length() : close + 1;
            return TokenKind.VARIABLE;
        }
        if ("$?^".indexOf(next) >= 0) {
            pos += 2;
            return TokenKind.VARIABLE;
        }
        if (!isWordChar(next)) {
            return word();
        }
        pos++;
        skipWordChars();
        while (peek(0) == ':' && isWordChar(peek(1))) {
            pos++;
            skipWordChars();
        }
        return TokenKind.VARIABLE;
    }

    private TokenKind splat() {
        if (!Character.isLetter(peek(1)) && peek(1) != '_') {
            pos++;
            return TokenKind.OPERATOR;
        }
        pos++;
        skipWordChars();
        return TokenKind.VARIABLE;
    }

    private TokenKind bracket() {
        int end = typeEnd();
        if (end < 0) {
            pos++;
            return TokenKind.PLAIN;
        }
        pos = end;
        return TokenKind.TYPE;
    }

    /** Кінець літерала типу `[...]` (з вкладеними дужками) або -1, якщо це не тип. */
    private int typeEnd() {
        if (!Character.isLetter(peek(1)) && peek(1) != '_') {
            return -1;
        }
        int depth = 0;
        for (int i = pos; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '[') {
                depth++;
            } else if (c == ']') {
                depth--;
                if (depth == 0) {
                    return i + 1;
                }
            } else if (!Character.isLetterOrDigit(c) && "_.,+` ".indexOf(c) < 0) {
                return -1;
            }
        }
        return -1;
    }

    private TokenKind dash() {
        char next = peek(1);
        if (Character.isDigit(next) && numberEnd(pos + 1) > 0) {
            pos = numberEnd(pos + 1);
            return TokenKind.NUMBER;
        }
        if (next == '-' && Character.isLetter(peek(2))) {
            pos += 2;
            while (isWordChar(peek(0)) || peek(0) == '-') {
                pos++;
            }
            return TokenKind.PARAMETER;
        }
        if (Character.isLetter(next) || next == '_') {
            int start = pos;
            pos++;
            skipWordChars();
            if (OPERATOR_WORD.matcher(text.substring(start, pos)).matches()) {
                return TokenKind.OPERATOR;
            }
            if (peek(0) == ':' && peek(1) != ':') {
                pos++;
            }
            return TokenKind.PARAMETER;
        }
        pos++;
        if (peek(0) == '-' || peek(0) == '=') {
            pos++;
        }
        return TokenKind.OPERATOR;
    }

    private TokenKind word() {
        int start = pos;
        pos++;
        while (pos < text.length() && !Character.isWhitespace(text.charAt(pos)) && WORD_END.indexOf(text.charAt(pos)) < 0) {
            pos++;
        }
        String word = text.substring(start, pos);
        if (commandPosition) {
            return KEYWORDS.contains(word.toLowerCase(Locale.ROOT)) ? TokenKind.KEYWORD : TokenKind.COMMAND;
        }
        if (previous == TokenKind.VARIABLE && word.equalsIgnoreCase("in")) {
            return TokenKind.KEYWORD;
        }
        return isPath(word) ? TokenKind.PATH : TokenKind.PLAIN;
    }

    private static boolean isPath(String word) {
        return word.equals(".") || word.equals("..") || word.equals("~")
                || word.indexOf('\\') >= 0 || word.indexOf('/', 1) > 0
                || (word.length() == 2 && Character.isLetter(word.charAt(0)) && word.charAt(1) == ':');
    }

    /** Кінець числового літерала, що починається з {@code from}, або -1, якщо це не число. */
    private int numberEnd(int from) {
        Matcher m = NUMBER.matcher(text).region(from, text.length());
        if (!m.lookingAt()) {
            return -1;
        }
        int end = m.end();
        boolean boundary = end == text.length() || Character.isWhitespace(text.charAt(end))
                || NUMBER_BOUNDARY.indexOf(text.charAt(end)) >= 0 || text.startsWith("..", end);
        return boundary ? end : -1;
    }

    private void skipWordChars() {
        while (isWordChar(peek(0))) {
            pos++;
        }
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private char peek(int offset) {
        int i = pos + offset;
        return i < text.length() ? text.charAt(i) : 0;
    }
}

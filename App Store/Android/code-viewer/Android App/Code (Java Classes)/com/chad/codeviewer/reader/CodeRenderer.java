package com.chad.codeviewer.reader;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CodeRenderer {
    private static final Pattern TOKENS = Pattern.compile(
        "//[^\\n]*|/\\*[\\s\\S]*?(?:\\*/|\\z)|R\"([A-Za-z0-9_]{0,16})\\([\\s\\S]*?\\)\\1\"|\"(?:\\\\[\\s\\S]|[^\"\\\\])*\"|'(?:\\\\[\\s\\S]|[^'\\\\])*'|(?m:^[ \\t]*#[^\\n]*)|\\b(?:0[xX][0-9a-fA-F]+|\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)[uUlLfF]*\\b|\\b[A-Za-z_][A-Za-z_0-9]*\\b|[{}();:]");
    private static final String KEYWORDS = " alignas alignof auto bool break case catch char char8_t char16_t char32_t class concept const consteval constexpr constinit continue co_await co_return co_yield decltype default delete do double else enum explicit export extern false float for friend goto if inline int long mutable namespace new noexcept nullptr operator private protected public register requires return short signed sizeof static static_assert struct switch template this thread_local throw true try typedef typeid typename union unsigned using virtual void volatile wchar_t while ";
    private static final Pattern CONTROL = Pattern.compile("\\b(if|else|for|while|switch|catch|try|do)\\b");
    private static final Pattern DECLARATION = Pattern.compile("\\b(class|struct|enum|namespace|union)\\b");

    private CodeRenderer() {}

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;")
            .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String color(String token) {
        String trim = token.trim();
        if (token.startsWith("//") || token.startsWith("/*")) return "comment";
        if (token.startsWith("\"") || token.startsWith("'") || token.startsWith("R\"")) return "string";
        if (trim.startsWith("#")) return "directive";
        if (!token.isEmpty() && Character.isDigit(token.charAt(0))) return "number";
        if (KEYWORDS.contains(" " + token + " ")) return "keyword";
        return "";
    }

    public static String render(String input, boolean dark, boolean blocks, boolean cpp) {
        String source = input.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = source.split("\n", -1);
        List<StringBuilder> formatted = new ArrayList<>();
        for (String ignored : lines) formatted.add(new StringBuilder());
        List<Block> ranges = new ArrayList<>();
        List<Block> stack = new ArrayList<>();
        StringBuilder statement = new StringBuilder();
        int statementLine = 0;
        int line = 0;
        int last = 0;
        Matcher matcher = TOKENS.matcher(source);

        if (cpp) {
            while (matcher.find()) {
                String gap = source.substring(last, matcher.start());
                append(formatted, line, gap, "");
                if (gap.indexOf('\n') >= 0 && statement.toString().trim().isEmpty()) {
                    statementLine = line + newlines(gap);
                }
                line += newlines(gap);
                String token = matcher.group();
                String kind = color(token);

                if (token.equals("{")) {
                    String prefix = statement.toString();
                    boolean marked = !DECLARATION.matcher(prefix).find()
                        && (prefix.contains(")") || CONTROL.matcher(prefix).find());
                    stack.add(new Block(Math.max(0, statementLine), line, marked, stack.size()));
                    statement.setLength(0);
                    statementLine = line;
                } else if (token.equals("}")) {
                    if (!stack.isEmpty()) {
                        Block block = stack.remove(stack.size() - 1);
                        block.end = line;
                        if (block.marked) ranges.add(block);
                    }
                    statement.setLength(0);
                    statementLine = line;
                } else if (token.equals(";") || token.equals(":") && (statement.toString().trim().matches("public|private|protected"))) {
                    statement.setLength(0);
                    statementLine = line;
                } else if (!kind.equals("comment") && !kind.equals("directive")) {
                    if (statement.toString().trim().isEmpty()) statementLine = line;
                    statement.append(token).append(' ');
                    if (statement.length() > 4096) statement.delete(0, statement.length() - 4096);
                }
                append(formatted, line, token, kind);
                line += newlines(token);
                last = matcher.end();
            }
        }
        append(formatted, line, source.substring(last), "");

        StringBuilder html = new StringBuilder("<!doctype html><html><head><meta name='viewport' content='width=device-width, initial-scale=1'><meta http-equiv='Content-Security-Policy' content=\"default-src 'none'; style-src 'unsafe-inline'\"><style>");
        html.append("html,body{margin:0;background:").append(dark ? "#15171b;color:#e8eaf0" : "#fff;color:#20232a")
            .append("}body{font-family:monospace;font-size:14px;line-height:1.65;tab-size:4}main{width:max-content;min-width:100%;padding:14px 12px;box-sizing:border-box}.line{white-space:pre;min-height:1.65em;padding:0 8px;box-sizing:border-box}.keyword{color:")
            .append(dark ? "#c4a0ff" : "#7537b4").append("}.comment{color:").append(dark ? "#92b69a" : "#647d66")
            .append("}.string{color:").append(dark ? "#9fdb9b" : "#25743c").append("}.number{color:").append(dark ? "#ffc18b" : "#a95016")
            .append("}.directive{color:").append(dark ? "#90c2ff" : "#155aab").append("}</style></head><body><main>");
        for (int i = 0; i < lines.length; i++) {
            html.append("<div class='line'");
            if (blocks && cpp) {
                Block chosen = null;
                for (Block b : ranges) {
                    if (b.start <= i && b.end >= i && (chosen == null || b.depth > chosen.depth)) chosen = b;
                }
                if (chosen != null) {
                    String tint = dark ? "rgba(133,99,205,.23)" : "rgba(118,93,195,.15)";
                    html.append(" style='background:linear-gradient(90deg,").append(tint).append(",transparent 95%);");
                    if (i == chosen.start) html.append("border-top-left-radius:9px;");
                    if (i == chosen.end) html.append("border-bottom-left-radius:9px;");
                    html.append("'");
                }
            }
            html.append(">").append(formatted.get(i).length() == 0 ? " " : formatted.get(i)).append("</div>");
        }
        return html.append("</main></body></html>").toString();
    }

    private static int newlines(String text) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) == '\n') count++;
        return count;
    }

    private static void append(List<StringBuilder> lines, int index, String text, String style) {
        String[] pieces = text.split("\n", -1);
        for (int i = 0; i < pieces.length; i++) {
            if (pieces[i].isEmpty()) continue;
            StringBuilder out = lines.get(index + i);
            if (!style.isEmpty()) out.append("<span class='").append(style).append("'>");
            out.append(escape(pieces[i]));
            if (!style.isEmpty()) out.append("</span>");
        }
    }

    private static final class Block {
        final int start;
        int end;
        final boolean marked;
        final int depth;
        Block(int start, int end, boolean marked, int depth) {
            this.start = start; this.end = end; this.marked = marked; this.depth = depth;
        }
    }
}

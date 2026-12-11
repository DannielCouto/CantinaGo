package pt.ua.cantinago.accounts;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import pt.ua.cantinago.accounts.ImportError.Code;

/**
 * SCRUM-1133: reads the CSV the administrator uploads to create accounts in bulk.
 *
 * <p>Header {@code name,email,password,roles}, one account per line, roles separated by {@code |}.
 * Fields are separated by {@code ,} or, as Excel in Portuguese saves them, by {@code ;} (taken from
 * the header). Quoted fields follow RFC 4180 but cannot span lines. Blank lines are skipped. Fields
 * are trimmed, except the password, which is kept as written (as in {@code POST /api/users}).
 */
public final class AccountCsv {

    public static final int MAX_ROWS = 200;
    private static final String BOM = "\uFEFF";
    static final List<String> HEADER = List.of("name", "email", "password", "roles");

    /** One account as written in the file; checked by {@link AccountImportService}. */
    public record Row(int line, String name, String email, String password, String roles) {}

    private AccountCsv() {}

    /** UTF-8 (with or without BOM) or, when the bytes are not valid UTF-8, Windows-1252. */
    public static String decode(byte[] bytes) {
        try {
            String text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
            return text.startsWith(BOM) ? text.substring(1) : text;
        } catch (CharacterCodingException notUtf8) {
            return new String(bytes, Charset.forName("windows-1252"));
        }
    }

    /** The rows of the file, or an {@link AccountImportException} listing every badly formed line. */
    public static List<Row> parse(String content) {
        String[] lines = content.split("\r\n|\n|\r", -1);
        int header = firstNonBlank(lines);
        if (header < 0) {
            throw fileError(Code.EMPTY, "The file has no accounts");
        }
        char separator = lines[header].indexOf(';') >= 0 && lines[header].indexOf(',') < 0 ? ';' : ',';
        List<String> names = split(lines[header], separator);
        if (names == null || !names.stream().map(n -> n.trim().toLowerCase(Locale.ROOT)).toList().equals(HEADER)) {
            throw new AccountImportException(List.of(new ImportError(header + 1, Code.HEADER,
                    "The first line must be " + String.join(String.valueOf(separator), HEADER))));
        }

        List<Row> rows = new ArrayList<>();
        List<ImportError> errors = new ArrayList<>();
        for (int i = header + 1; i < lines.length; i++) {
            if (lines[i].isBlank()) {
                continue;
            }
            int line = i + 1;
            List<String> fields = split(lines[i], separator);
            if (fields == null || fields.size() != HEADER.size()) {
                errors.add(new ImportError(line, Code.COLUMNS,
                        "Expected " + HEADER.size() + " fields: " + String.join(", ", HEADER)));
                continue;
            }
            rows.add(new Row(line, fields.get(0).trim(), fields.get(1).trim(), fields.get(2), fields.get(3).trim()));
        }
        if (!errors.isEmpty()) {
            throw new AccountImportException(errors);
        }
        if (rows.isEmpty()) {
            throw fileError(Code.EMPTY, "The file has no accounts");
        }
        if (rows.size() > MAX_ROWS) {
            throw fileError(Code.TOO_MANY_ROWS, "At most " + MAX_ROWS + " accounts per file");
        }
        return rows;
    }

    private static int firstNonBlank(String[] lines) {
        for (int i = 0; i < lines.length; i++) {
            if (!lines[i].isBlank()) {
                return i;
            }
        }
        return -1;
    }

    /** The fields of one line as written, or null when a quote is not closed. */
    private static List<String> split(String line, char separator) {
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    field.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    field.append(c);
                }
            } else if (c == '"' && field.toString().isBlank()) {
                field.setLength(0);
                quoted = true;
            } else if (c == separator) {
                fields.add(field.toString());
                field.setLength(0);
            } else {
                field.append(c);
            }
        }
        if (quoted) {
            return null;
        }
        fields.add(field.toString());
        return fields;
    }

    private static AccountImportException fileError(Code code, String message) {
        return new AccountImportException(List.of(new ImportError(0, code, message)));
    }
}

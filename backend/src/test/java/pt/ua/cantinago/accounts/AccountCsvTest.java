package pt.ua.cantinago.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import pt.ua.cantinago.accounts.AccountCsv.Row;
import pt.ua.cantinago.accounts.ImportError.Code;

/** SCRUM-1133: the CSV the administrator uploads to create accounts in bulk. */
class AccountCsvTest {

    @Test
    void readsOneRowPerAccountWithTheirLineNumbers() {
        List<Row> rows = AccountCsv.parse("""
                name,email,password,roles
                Rita Nunes,rita@ua.test,a-password,TECHNICIAN
                Rui Matos,rui2@ua.test,b-password,STAFF|COURIER
                """);

        assertThat(rows).containsExactly(
                new Row(2, "Rita Nunes", "rita@ua.test", "a-password", "TECHNICIAN"),
                new Row(3, "Rui Matos", "rui2@ua.test", "b-password", "STAFF|COURIER"));
    }

    @Test
    void headerIsCaseInsensitiveAndFieldsAreTrimmed() {
        List<Row> rows = AccountCsv.parse("Name , EMAIL,Password,Roles\r\n  Rita Nunes , rita@ua.test ,a-password, TECHNICIAN \r\n");

        assertThat(rows).containsExactly(new Row(2, "Rita Nunes", "rita@ua.test", "a-password", "TECHNICIAN"));
    }

    /** The password is kept as written, as in POST /api/users; otherwise the person could not log in. */
    @Test
    void passwordKeepsItsSpaces() {
        List<Row> rows = AccountCsv.parse("name,email,password,roles\nRita Nunes,rita@ua.test, a password ,STAFF\n"
                + "Rui Matos,rui2@ua.test,  b-password  ,STAFF\n");

        assertThat(rows).extracting(Row::password).containsExactly(" a password ", "  b-password  ");
    }

    /** Excel in Portuguese saves CSV with ";" between the fields. */
    @Test
    void acceptsSemicolonAsSeparator() {
        List<Row> rows = AccountCsv.parse("name;email;password;roles\nRita Nunes;rita@ua.test;a-password;TECHNICIAN\n");

        assertThat(rows).containsExactly(new Row(2, "Rita Nunes", "rita@ua.test", "a-password", "TECHNICIAN"));
    }

    @Test
    void quotedFieldsMayHoldTheSeparatorAndQuotes() {
        List<Row> rows = AccountCsv.parse("""
                name,email,password,roles
                "Nunes, Rita",rita@ua.test,"pass""word,1",TECHNICIAN
                """);

        assertThat(rows.get(0).name()).isEqualTo("Nunes, Rita");
        assertThat(rows.get(0).password()).isEqualTo("pass\"word,1");
    }

    @Test
    void skipsBlankLinesButKeepsTheRealLineNumbers() {
        List<Row> rows = AccountCsv.parse("name,email,password,roles\n\nRita Nunes,rita@ua.test,a-password,STAFF\n   \n");

        assertThat(rows).extracting(Row::line).containsExactly(3);
    }

    @Test
    void wrongNumberOfFieldsIsReportedForEachLine() {
        assertThatThrownBy(() -> AccountCsv.parse("""
                        name,email,password,roles
                        Rita Nunes,rita@ua.test,a-password
                        Rui Matos,rui2@ua.test,b-password,STAFF
                        Ana,ana@ua.test,c-password,STAFF,extra
                        """))
                .isInstanceOfSatisfying(AccountImportException.class, e -> assertThat(e.errors())
                        .extracting(ImportError::line, ImportError::code)
                        .containsExactly(
                                org.assertj.core.groups.Tuple.tuple(2, Code.COLUMNS),
                                org.assertj.core.groups.Tuple.tuple(4, Code.COLUMNS)));
    }

    @Test
    void unclosedQuoteIsAnError() {
        assertThatThrownBy(() -> AccountCsv.parse("name,email,password,roles\n\"Rita Nunes,rita@ua.test,a-password,STAFF\n"))
                .isInstanceOfSatisfying(AccountImportException.class, e -> assertThat(e.errors())
                        .extracting(ImportError::code).containsExactly(Code.COLUMNS));
    }

    @Test
    void missingOrWrongHeaderIsAnError() {
        assertThatThrownBy(() -> AccountCsv.parse("Rita Nunes,rita@ua.test,a-password,STAFF\n"))
                .isInstanceOfSatisfying(AccountImportException.class, e -> assertThat(e.errors())
                        .extracting(ImportError::line, ImportError::code)
                        .containsExactly(org.assertj.core.groups.Tuple.tuple(1, Code.HEADER)));
    }

    @Test
    void fileWithoutAccountsIsAnError() {
        assertThatThrownBy(() -> AccountCsv.parse("name,email,password,roles\n\n"))
                .isInstanceOfSatisfying(AccountImportException.class, e -> assertThat(e.errors())
                        .extracting(ImportError::code).containsExactly(Code.EMPTY));
        assertThatThrownBy(() -> AccountCsv.parse(""))
                .isInstanceOfSatisfying(AccountImportException.class, e -> assertThat(e.errors())
                        .extracting(ImportError::code).containsExactly(Code.EMPTY));
    }

    /** Boundary of the size limit: 200 accounts are read, 201 are refused. */
    @Test
    void readsUpToTheMaximumNumberOfAccounts() {
        assertThat(AccountCsv.parse(csvWith(AccountCsv.MAX_ROWS))).hasSize(200);

        assertThatThrownBy(() -> AccountCsv.parse(csvWith(AccountCsv.MAX_ROWS + 1)))
                .isInstanceOfSatisfying(AccountImportException.class, e -> assertThat(e.errors())
                        .extracting(ImportError::code).containsExactly(Code.TOO_MANY_ROWS));
    }

    @Test
    void decodesUtf8WithOrWithoutBom() {
        byte[] utf8 = "name,email,password,roles\nInês Carvalho,ines2@ua.test,a-password,STAFF\n"
                .getBytes(StandardCharsets.UTF_8);
        byte[] withBom = new byte[utf8.length + 3];
        withBom[0] = (byte) 0xEF;
        withBom[1] = (byte) 0xBB;
        withBom[2] = (byte) 0xBF;
        System.arraycopy(utf8, 0, withBom, 3, utf8.length);

        assertThat(AccountCsv.parse(AccountCsv.decode(utf8)).get(0).name()).isEqualTo("Inês Carvalho");
        assertThat(AccountCsv.parse(AccountCsv.decode(withBom)).get(0).name()).isEqualTo("Inês Carvalho");
    }

    /** Excel on Windows may save the file in Windows-1252, which is not valid UTF-8. */
    @Test
    void decodesWindows1252WhenTheFileIsNotUtf8() {
        byte[] cp1252 = "name,email,password,roles\nInês Carvalho,ines2@ua.test,a-password,STAFF\n"
                .getBytes(Charset.forName("windows-1252"));

        assertThat(AccountCsv.parse(AccountCsv.decode(cp1252)).get(0).name()).isEqualTo("Inês Carvalho");
    }

    private static String csvWith(int accounts) {
        StringBuilder csv = new StringBuilder("name,email,password,roles\n");
        for (int i = 1; i <= accounts; i++) {
            csv.append("Conta ").append(i).append(",conta").append(i).append("@ua.test,a-password,STAFF\n");
        }
        return csv.toString();
    }
}

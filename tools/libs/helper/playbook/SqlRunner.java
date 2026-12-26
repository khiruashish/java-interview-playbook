package playbook;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;

/** Runs each SQL file on a fresh H2 database in Oracle mode. Prints rows as "a | b", "error" for a failed statement, and "=== file" between files. */
public class SqlRunner {
    static final String[] SAMPLE = {
        "create table dept(id number(4) primary key, name varchar2(20))",
        "insert into dept values (10,'Sales'),(20,'IT'),(30,'HR')",
        "create table emp(id number(4) primary key, name varchar2(20), dept_id number(4), salary number(8), hired date, manager_id number(4))",
        "insert into emp values (1,'Asha',10,24000,date '2019-01-10',null),(2,'Ravi',10,17000,date '2020-03-01',1),(3,'Li',20,17000,date '2021-06-15',1),(4,'Omar',20,14000,date '2022-02-20',3),(5,'Eva',null,9000,date '2023-09-05',1)"
    };

    public static void main(String[] files) throws Exception {
        int n = 0;
        for (String file : files) {
            System.out.println("=== " + file);
            String url = "jdbc:h2:mem:sql" + n++ + ";MODE=Oracle";
            try (var con = DriverManager.getConnection(url); var st = con.createStatement()) {
                for (String s : SAMPLE) st.execute(s);
                String text = Files.readString(Path.of(file)).replaceAll("(?m)--.*$", "");
                for (String sql : text.split(";")) {
                    if (sql.isBlank()) continue;
                    try {
                        if (st.execute(sql)) try (var rs = st.getResultSet()) {
                            int columns = rs.getMetaData().getColumnCount();
                            while (rs.next()) {
                                var row = new StringBuilder();
                                for (int i = 1; i <= columns; i++) row.append(i > 1 ? " | " : "").append(rs.getString(i));
                                System.out.println(row);
                            }
                        }
                    } catch (SQLException e) {
                        System.out.println("error");
                        System.err.println(file + ": " + e.getMessage().lines().findFirst().orElse(""));
                    }
                }
            }
        }
    }
}

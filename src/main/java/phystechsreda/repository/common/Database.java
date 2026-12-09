package phystechsreda.repository.common;

import javax.sql.DataSource;
import org.postgresql.ds.PGSimpleDataSource;

public final class Database {
    private Database() {
    }

    public static DataSource dataSource(String url, String user, String password) {
        if (url == null || user == null || password == null) {
            throw new IllegalArgumentException("connection settings are null");
        }
        PGSimpleDataSource source = new PGSimpleDataSource();
        source.setUrl(url);
        source.setUser(user);
        source.setPassword(password);
        return source;
    }
}

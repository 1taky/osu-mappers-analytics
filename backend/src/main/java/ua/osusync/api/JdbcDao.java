package ua.osusync.api;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public final class JdbcDao implements Dao {
    private final String url, user, password;
    private final ThreadLocal<Connection> conn = new ThreadLocal<>();

    public JdbcDao(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    private Connection connection() throws SQLException {
        Connection c = conn.get();
        if (c == null || c.isClosed() || !c.isValid(2)) {
            if (c != null) try { c.close(); } catch (SQLException ignored) { }
            c = DriverManager.getConnection(url, user, password);
            c.setReadOnly(true);
            conn.set(c);
        }
        return c;
    }

    @Override
    public String queryJson(String sql, List<Object> params) throws SQLException {
        String wrapped = "SELECT coalesce(json_agg(t), '[]'::json)::text FROM (" + sql + ") t";
        try (PreparedStatement ps = connection().prepareStatement(wrapped)) {
            for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getString(1);
            }
        }
    }
}

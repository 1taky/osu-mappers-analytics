package ua.osusync.api;

import java.util.List;

public interface Dao {
    String queryJson(String sql, List<Object> params) throws Exception;
}

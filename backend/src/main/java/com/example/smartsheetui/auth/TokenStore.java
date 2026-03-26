
package com.example.smartsheetui.auth;

import java.util.Map;

public interface TokenStore {
    void save(String userId, Map<String, Object> token);
    Map<String, Object> load(String userId);
}

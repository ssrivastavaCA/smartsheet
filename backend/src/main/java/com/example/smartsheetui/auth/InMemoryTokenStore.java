
package com.example.smartsheetui.auth;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class InMemoryTokenStore implements TokenStore {
    private final Map<String, Map<String, Object>> store = new ConcurrentHashMap<>();
    @Override
    public void save(String userId, Map<String, Object> token) { store.put(userId, token); }
    @Override
    public Map<String, Object> load(String userId) { return store.get(userId); }
}

package dev.leaklab;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class LeakLabService {

    private final Map<String, String> lruCache;

    public LeakLabService(
            @Value("${maximum.cache.size:100}") int cacheSize) {

        this.lruCache = Collections.synchronizedMap(
        new LinkedHashMap<>(16, 0.75f, true) {
             @Override
            protected boolean removeEldestEntry(
                    Map.Entry<String, String> entry) {
                return size() > cacheSize;
            }
        });
    }

    public void saveSession(String userId) {
        lruCache.put(
                userId,
                "Saved session for user: " + userId
        );
    }

    public String getSession(String userId) {
        return lruCache.get(userId);
    }

    public boolean containsKey(String userId) {
        return lruCache.containsKey(userId);
    }
        
}

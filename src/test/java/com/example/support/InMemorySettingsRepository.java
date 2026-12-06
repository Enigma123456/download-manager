package com.example.support;

import com.example.repository.SettingsRepository;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Налаштування в пам'яті: тести логіки налаштувань не потребують справжньої БД. */
public class InMemorySettingsRepository extends SettingsRepository {
    private final Map<String, String> values = new HashMap<>();

    public InMemorySettingsRepository() {
        super(null);
    }

    @Override
    public synchronized Optional<String> get(String key) {
        return Optional.ofNullable(values.get(key));
    }

    @Override
    public synchronized void set(String key, String value) {
        values.put(key, value);
    }
}

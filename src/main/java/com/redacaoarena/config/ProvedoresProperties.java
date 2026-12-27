package com.redacaoarena.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "redacao")
public class ProvedoresProperties {

    private List<Provedor> providers = List.of();

    public List<Provedor> getProviders() {
        return providers;
    }

    public void setProviders(List<Provedor> providers) {
        this.providers = providers;
    }

    /** Provedores habilitados, na ordem da cadeia configurada. */
    public List<Provedor> habilitados() {
        return providers.stream().filter(Provedor::effectiveEnabled).toList();
    }

    public static class Provedor {
        private String id;
        private String name;
        private String baseUrl;
        private String apiKey;
        private String model;
        private Boolean enabled;
        private boolean mock;

        public boolean effectiveEnabled() {
            if (mock) {
                return Boolean.TRUE.equals(enabled);
            }
            return apiKey != null && !apiKey.isBlank();
        }

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
        public Boolean getEnabled() { return enabled; }
        public void setEnabled(Boolean enabled) { this.enabled = enabled; }
        public boolean isMock() { return mock; }
        public void setMock(boolean mock) { this.mock = mock; }
    }
}

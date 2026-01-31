package analyzer;

import java.util.Objects;

// UPDATED: Added Comparable for sorted reporting
public class ApiSignature implements Comparable<ApiSignature> {
    private final String method;
    private final String urlTemplate;

    public ApiSignature(String method, String urlTemplate) {
        this.method = method;
        this.urlTemplate = urlTemplate;
    }

    @Override
    public String toString() {
        return method + " " + urlTemplate;
    }

    // Critical for grouping "Duplicate" and "N+1" calls
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ApiSignature that = (ApiSignature) o;
        return Objects.equals(method, that.method) &&
                Objects.equals(urlTemplate, that.urlTemplate);
    }

    @Override
    public int hashCode() {
        return Objects.hash(method, urlTemplate);
    }

    // Sorts APIs in the dashboard: GET /a before POST /b
    @Override
    public int compareTo(ApiSignature o) {
        int methodCompare = this.method.compareTo(o.method);
        if (methodCompare != 0) return methodCompare;
        return this.urlTemplate.compareTo(o.urlTemplate);
    }

    public String getMethod() { return method; }
    public String getUrlTemplate() { return urlTemplate; }
}
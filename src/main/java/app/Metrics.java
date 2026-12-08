package app;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Prometheus metrics for the converter, written in the text exposition format (Week 12).
 *
 * http_requests_total{method,route,code}      - a counter: how many requests were answered
 * http_request_duration_seconds{method,route} - a histogram: how long they took
 *
 * The route label is the route template ("/convert"), never the raw URL with its query,
 * so the number of series stays small and fixed. Any other path is "unmatched".
 */
public final class Metrics {

    /** The upper bounds of the histogram buckets, in seconds (the Prometheus defaults). */
    static final double[] BUCKETS = {0.005, 0.01, 0.025, 0.05, 0.1, 0.25, 0.5, 1, 2.5, 5, 10};

    /** The routes the service knows. They are the only values the route label can take. */
    static final java.util.Set<String> ROUTES = java.util.Set.of("/", "/healthz", "/convert", "/metrics");

    // key "method|route|code" -> count
    private static final Map<String, Long> requests = new TreeMap<>();
    // key "method|route" -> histogram
    private static final Map<String, Histogram> durations = new TreeMap<>();

    private Metrics() {
    }

    /** The route label for a request path. */
    static String route(String path) {
        return ROUTES.contains(path) ? path : "unmatched";
    }

    /** Count one answered request and record how long it took. */
    static synchronized void observe(String method, String route, int code, double seconds) {
        requests.merge(method + "|" + route + "|" + code, 1L, Long::sum);
        durations.computeIfAbsent(method + "|" + route, k -> new Histogram()).observe(seconds);
    }

    /** Everything, in the Prometheus text format that GET /metrics serves. */
    static synchronized String render() {
        StringBuilder sb = new StringBuilder();
        sb.append("# HELP http_requests_total Requests answered, by method, route and status code.\n");
        sb.append("# TYPE http_requests_total counter\n");
        for (Map.Entry<String, Long> e : requests.entrySet()) {
            String[] k = e.getKey().split("\\|");
            sb.append("http_requests_total{method=\"").append(k[0])
              .append("\",route=\"").append(k[1])
              .append("\",code=\"").append(k[2]).append("\"} ")
              .append(e.getValue()).append('\n');
        }

        sb.append("# HELP http_request_duration_seconds Time to answer a request, in seconds.\n");
        sb.append("# TYPE http_request_duration_seconds histogram\n");
        for (Map.Entry<String, Histogram> e : durations.entrySet()) {
            String[] k = e.getKey().split("\\|");
            String labels = "method=\"" + k[0] + "\",route=\"" + k[1] + "\"";
            Histogram h = e.getValue();
            long cumulative = 0;
            for (int i = 0; i < BUCKETS.length; i++) {
                cumulative += h.counts[i];
                sb.append("http_request_duration_seconds_bucket{").append(labels)
                  .append(",le=\"").append(format(BUCKETS[i])).append("\"} ")
                  .append(cumulative).append('\n');
            }
            sb.append("http_request_duration_seconds_bucket{").append(labels)
              .append(",le=\"+Inf\"} ").append(h.count).append('\n');
            sb.append("http_request_duration_seconds_sum{").append(labels).append("} ")
              .append(format(h.sum)).append('\n');
            sb.append("http_request_duration_seconds_count{").append(labels).append("} ")
              .append(h.count).append('\n');
        }
        return sb.toString();
    }

    private static String format(double d) {
        return String.format(Locale.ROOT, "%s", Double.toString(d));
    }

    /** One histogram series: a count per bucket (not cumulative), the sum and the total count. */
    private static final class Histogram {
        final long[] counts = new long[BUCKETS.length];
        double sum;
        long count;

        void observe(double seconds) {
            for (int i = 0; i < BUCKETS.length; i++) {
                if (seconds <= BUCKETS[i]) {
                    counts[i]++;
                    break;
                }
            }
            sum += seconds;
            count++;
        }
    }
}

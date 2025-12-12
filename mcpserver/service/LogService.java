package com.hackathon.mcpserver.service;

import com.hackathon.mcpserver.model.LogEntry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch._types.SortOrder;
import org.opensearch.client.opensearch._types.query_dsl.Query;
import org.opensearch.client.opensearch.core.SearchRequest;
import org.opensearch.client.opensearch.core.SearchResponse;
import org.opensearch.client.opensearch.core.search.Hit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class LogService {

    private final OpenSearchClient openSearchClient;

    @Value("${opensearch.log-index:logs-*}")
    private String logIndex;

    @Value("${opensearch.default-size:100}")
    private int defaultSize;

    public List<LogEntry> fetchLogs(String query, String level, String service, 
                                     String startTime, String endTime, Integer size) {
        try {
            int resultSize = size != null ? size : defaultSize;
            
            SearchRequest.Builder searchBuilder = new SearchRequest.Builder()
                .index(logIndex)
                .size(resultSize)
                .sort(s -> s.field(f -> f.field("@timestamp").order(SortOrder.Desc)));

            // Build query with all conditions
            Query finalQuery;
            
            boolean hasFilters = (query != null && !query.trim().isEmpty()) ||
                                (level != null && !level.trim().isEmpty()) ||
                                (service != null && !service.trim().isEmpty()) ||
                                (startTime != null || endTime != null);

            if (!hasFilters) {
                // No filters, use match all
                finalQuery = Query.of(q -> q.matchAll(m -> m));
            } else {
                // Build bool query with all conditions
                finalQuery = Query.of(q -> q.bool(b -> {
                    // Add text query if provided
                    if (query != null && !query.trim().isEmpty()) {
                        b.must(m -> m.multiMatch(mm -> mm
                            .query(query)
                            .fields("message^2", "logger", "service", "metadata.*")
                            .fuzziness("AUTO")
                        ));
                    }
                    
                    // Add level filter
                    if (level != null && !level.trim().isEmpty()) {
                        b.must(m -> m.term(t -> t.field("level").value(level.toLowerCase())));
                    }
                    
                    // Add service filter
                    if (service != null && !service.trim().isEmpty()) {
                        b.must(m -> m.term(t -> t.field("service").value(service)));
                    }
                    
                    // Add time range filter
                    if (startTime != null || endTime != null) {
                        b.must(m -> m.range(r -> {
                            r.field("@timestamp");
                            if (startTime != null) {
                                r.gte(g -> g.time(startTime));
                            }
                            if (endTime != null) {
                                r.lte(l -> l.time(endTime));
                            }
                            return r;
                        }));
                    }
                    
                    return b;
                }));
            }

            searchBuilder.query(finalQuery);

            SearchResponse<Map> response = openSearchClient.search(searchBuilder.build(), Map.class);

            return parseLogResponse(response);

        } catch (Exception e) {
            log.error("Error fetching logs from OpenSearch", e);
            return new ArrayList<>();
        }
    }

    public List<LogEntry> fetchRecentLogs(int minutes, Integer size) {
        try {
            Instant endTime = Instant.now();
            Instant startTime = endTime.minusSeconds(minutes * 60L);
            
            DateTimeFormatter formatter = DateTimeFormatter.ISO_INSTANT;
            String startTimeStr = formatter.format(startTime);
            String endTimeStr = formatter.format(endTime);

            return fetchLogs(null, null, null, startTimeStr, endTimeStr, size);
        } catch (Exception e) {
            log.error("Error fetching recent logs", e);
            return new ArrayList<>();
        }
    }

    public List<LogEntry> fetchLogsByLevel(String level, Integer size) {
        return fetchLogs(null, level, null, null, null, size);
    }

    public List<LogEntry> fetchLogsByService(String service, Integer size) {
        return fetchLogs(null, null, service, null, null, size);
    }

    private List<LogEntry> parseLogResponse(SearchResponse<Map> response) {
        List<LogEntry> logs = new ArrayList<>();

        for (Hit<Map> hit : response.hits().hits()) {
            LogEntry logEntry = new LogEntry();
            logEntry.setId(hit.id());
            
            if (hit.source() != null) {
                Map<String, Object> source = hit.source();
                
                // Extract timestamp
                if (source.containsKey("@timestamp")) {
                    logEntry.setTimestamp(source.get("@timestamp").toString());
                } else if (source.containsKey("timestamp")) {
                    logEntry.setTimestamp(source.get("timestamp").toString());
                }

                // Extract level
                if (source.containsKey("level")) {
                    logEntry.setLevel(source.get("level").toString());
                } else if (source.containsKey("severity")) {
                    logEntry.setLevel(source.get("severity").toString());
                }

                // Extract message
                if (source.containsKey("message")) {
                    logEntry.setMessage(source.get("message").toString());
                } else if (source.containsKey("log")) {
                    logEntry.setMessage(source.get("log").toString());
                }

                // Extract service
                if (source.containsKey("service")) {
                    logEntry.setService(source.get("service").toString());
                } else if (source.containsKey("application")) {
                    logEntry.setService(source.get("application").toString());
                }

                // Extract logger
                if (source.containsKey("logger")) {
                    logEntry.setLogger(source.get("logger").toString());
                } else if (source.containsKey("logger_name")) {
                    logEntry.setLogger(source.get("logger_name").toString());
                }

                // Extract thread
                if (source.containsKey("thread")) {
                    logEntry.setThread(source.get("thread").toString());
                } else if (source.containsKey("thread_name")) {
                    logEntry.setThread(source.get("thread_name").toString());
                }

                // Extract metadata (all other fields)
                Map<String, Object> metadata = new HashMap<>();
                for (Map.Entry<String, Object> entry : source.entrySet()) {
                    String key = entry.getKey();
                    if (!key.equals("@timestamp") && !key.equals("timestamp") &&
                        !key.equals("level") && !key.equals("severity") &&
                        !key.equals("message") && !key.equals("log") &&
                        !key.equals("service") && !key.equals("application") &&
                        !key.equals("logger") && !key.equals("logger_name") &&
                        !key.equals("thread") && !key.equals("thread_name")) {
                        metadata.put(key, entry.getValue());
                    }
                }
                logEntry.setMetadata(metadata);

                // Extract source
                if (source.containsKey("source")) {
                    logEntry.setSource(source.get("source").toString());
                } else if (source.containsKey("host")) {
                    logEntry.setSource(source.get("host").toString());
                }
            }

            logs.add(logEntry);
        }

        return logs;
    }

    public String getLogSummary(List<LogEntry> logs) {
        if (logs.isEmpty()) {
            return "No logs found.";
        }

        Map<String, Integer> levelCounts = new HashMap<>();
        Map<String, Integer> serviceCounts = new HashMap<>();

        for (LogEntry log : logs) {
            if (log.getLevel() != null) {
                levelCounts.put(log.getLevel(), levelCounts.getOrDefault(log.getLevel(), 0) + 1);
            }
            if (log.getService() != null) {
                serviceCounts.put(log.getService(), serviceCounts.getOrDefault(log.getService(), 0) + 1);
            }
        }

        StringBuilder summary = new StringBuilder();
        summary.append(String.format("Total logs: %d\n\n", logs.size()));
        
        if (!levelCounts.isEmpty()) {
            summary.append("Log levels:\n");
            levelCounts.forEach((level, count) -> 
                summary.append(String.format("  %s: %d\n", level, count))
            );
            summary.append("\n");
        }

        if (!serviceCounts.isEmpty()) {
            summary.append("Services:\n");
            serviceCounts.forEach((service, count) -> 
                summary.append(String.format("  %s: %d\n", service, count))
            );
        }

        return summary.toString();
    }
}


package mine.example.java_test;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class CrptApi {
    private static final String BASE_URL = "https://int.edo.crpt.tech/api/v1/";

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final TimeUnit timeUnit;
    private final int requestLimit;

    private final Semaphore semaphore;
    private final AtomicInteger requestCount;
    private volatile long windowStart;

    public CrptApi(TimeUnit timeUnit, int requestLimit) {
        if (requestLimit <= 0) {
            throw new IllegalArgumentException("requestLimit must be > 0");
        }
        this.timeUnit = Objects.requireNonNull(timeUnit);
        this.requestLimit = requestLimit;
        this.httpClient = HttpClient.newHttpClient();
        this.objectMapper = new ObjectMapper();
        this.semaphore = new Semaphore(requestLimit, true);
        this.requestCount = new AtomicInteger(0);
        this.windowStart = Instant.now().toEpochMilli();
    }

    public void createDocument(Document document, String signature) throws IOException, InterruptedException {
        acquirePermit();

        String body = objectMapper.writeValueAsString(document);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() >= 400) {
            throw new IOException("API error: " + response.statusCode() + " - " + response.body());
        }
    }

    private synchronized void acquirePermit() throws InterruptedException {
        long now = Instant.now().toEpochMilli();
        long intervalMillis = timeUnit.toMillis(1);

        if (now - windowStart >= intervalMillis) {
            windowStart = now;
            requestCount.set(0);
            semaphore.drainPermits();
            semaphore.release(requestLimit);
        }

        semaphore.acquire();
        requestCount.incrementAndGet();
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Document {
        public static class Description{
            @JsonProperty("participantInn") public String participantInn;
        }

        public static class Product{
            @JsonProperty("certificate_document") public String certificateDocument;
            @JsonProperty("certificate_document_date") public String certificateDocumentDate;
            @JsonProperty("certificate_document_number") public String certificateDocumentNumber;
            @JsonProperty("owner_inn") public String ownerInn;
            @JsonProperty("producer_inn") public String producerInn;
            @JsonProperty("production_date") public String productionDate;
            @JsonProperty("tnved_code") public String tnvedCode;
            @JsonProperty("uit_code") public String uitCode;
            @JsonProperty("uitu_code") public String uituCode;
        }

        @JsonProperty("doc_id") public String docId;
        @JsonProperty("doc_status") public String docStatus;
        @JsonProperty("doc_type") public String docType;
        @JsonProperty("importRequest") public boolean importRequest;
        @JsonProperty("owner_inn") public String ownerInn;
        @JsonProperty("participant_inn") public String participantInn;
        @JsonProperty("producer_inn") public String producerInn;
        @JsonProperty("production_date") public String productionDate;
        @JsonProperty("production_type") public String productionType;
        @JsonProperty("reg_date") public String regDate;
        @JsonProperty("reg_number") public String regNumber;
        @JsonProperty("description") public Description description;
        @JsonProperty("products") public List<Product> products;
    }
}


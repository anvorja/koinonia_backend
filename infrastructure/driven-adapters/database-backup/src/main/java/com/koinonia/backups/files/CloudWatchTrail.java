package com.koinonia.backups.files;

import com.koinonia.backups.model.BackupEvent;
import com.koinonia.backups.model.gateways.AuditTrail;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.http.ContentStreamProvider;
import software.amazon.awssdk.http.HttpExecuteRequest;
import software.amazon.awssdk.http.HttpExecuteResponse;
import software.amazon.awssdk.http.SdkHttpClient;
import software.amazon.awssdk.http.SdkHttpMethod;
import software.amazon.awssdk.http.SdkHttpRequest;
import software.amazon.awssdk.http.auth.aws.signer.AwsV4HttpSigner;
import software.amazon.awssdk.http.auth.spi.signer.SignedRequest;
import tools.jackson.databind.json.JsonMapper;

/**
 * A log of AWS that keeps each line for five years. The server may only add lines to it: it cannot read, change nor
 * erase them.
 */
class CloudWatchTrail implements AuditTrail {
    static final String STREAM = "respaldos";
    private static final Logger LOG = LoggerFactory.getLogger(CloudWatchTrail.class);
    private static final int ERROR_MAX = 500;

    private final SdkHttpClient http;
    private final AwsCredentialsProvider credentials;
    private final JsonMapper json;
    private final URI address;
    private final String region;
    private final String group;

    CloudWatchTrail(SdkHttpClient http, AwsCredentialsProvider credentials, JsonMapper json, URI address,
                    String region, String group) {
        this.http = http;
        this.credentials = credentials;
        this.json = json;
        this.address = address;
        this.region = region;
        this.group = group;
    }

    @Override
    public void keep(BackupEvent event) {
        try {
            send(json.writeValueAsString(Map.of("logGroupName", group, "logStreamName", STREAM, "logEvents",
                    List.of(Map.of("timestamp", event.at().toEpochMilli(), "message",
                            json.writeValueAsString(line(event)))))));
        } catch (IOException | SdkException failed) {
            // The alarm of the server looks at its errors. With this line nothing is lost, although it lasts less.
            LOG.error("The audit log did not keep {}", line(event), failed);
        }
    }

    private void send(String body) throws IOException {
        final ContentStreamProvider content = ContentStreamProvider.fromUtf8String(body);
        final SdkHttpRequest request = SdkHttpRequest.builder().uri(address).method(SdkHttpMethod.POST)
                .putHeader("Content-Type", "application/x-amz-json-1.1")
                .putHeader("Content-Length", String.valueOf(body.getBytes(StandardCharsets.UTF_8).length))
                .putHeader("X-Amz-Target", "Logs_20140328.PutLogEvents").build();
        final SignedRequest signed = AwsV4HttpSigner.create().sign(call -> call
                .identity(credentials.resolveCredentials()).request(request).payload(content)
                .putProperty(AwsV4HttpSigner.SERVICE_SIGNING_NAME, "logs")
                .putProperty(AwsV4HttpSigner.REGION_NAME, region));
        final HttpExecuteResponse answer = http.prepareRequest(HttpExecuteRequest.builder().request(signed.request())
                .contentStreamProvider(content).build()).call();
        final String said = answer.responseBody().isEmpty() ? ""
                : new String(answer.responseBody().get().readNBytes(ERROR_MAX), StandardCharsets.UTF_8);
        answer.responseBody().ifPresent(each -> each.abort());
        // It answers well also when it leaves the line out for being too old.
        if (!answer.httpResponse().isSuccessful() || said.contains("rejectedLogEventsInfo\":{")) {
            throw new IOException("CloudWatch answered " + answer.httpResponse().statusCode() + " " + said);
        }
    }

    private static Map<String, Object> line(BackupEvent event) {
        final Map<String, Object> line = new LinkedHashMap<>();
        line.put("id", event.id().toString());
        line.put("event", event.kind().name());
        line.put("at", event.at().toString());
        line.put("account", event.madeBy().toString());
        line.put("address", event.origin().address());
        line.put("browser", event.origin().browser());
        line.put("system", event.origin().system());
        line.put("agent", event.origin().agent());
        if (event.device() != null) {
            line.put("device", event.device());
        }
        if (event.file() != null) {
            line.put("copy", event.copyId().toString());
            line.put("file", event.file().name());
            line.put("size", event.file().size());
            line.put("digest", event.file().digest());
        }
        return line;
    }
}

package sdmxdl.grpc.v2;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.quarkiverse.mcp.server.ToolResponse;
import io.quarkiverse.mcp.server.test.McpAssured;
import io.quarkus.grpc.GrpcClient;
import io.quarkus.test.junit.QuarkusTest;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Checks that invalid request parameters are reported as invalid arguments, with an explicit message, in every
 * flavor: gRPC, REST and MCP.
 */
@QuarkusTest
public class InvalidArgumentTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    @GrpcClient
    SdmxWebManager grpc;

    @Test
    public void grpcGetData() {
        assertInvalidArgument(dataRequest().setStart("foo"), "foo");
        assertInvalidArgument(dataRequest().setFirstN(-1), "firstNObservations");
        assertInvalidArgument(dataRequest().setStart("2021").setEnd("2020"), "startPeriod");
        assertInvalidArgument(dataRequest().setDetailValue(42), "FULL");

        assertThat(grpc.getData(dataRequest().setFirstN(0).setLastN(0).build())
                        .await()
                        .atMost(TIMEOUT)
                        .getDataList())
                .hasSize(2);
    }

    @Test
    public void grpcListSources() {
        assertThatThrownBy(() -> grpc.listSources(WebSourcesRequestDto.newBuilder()
                                .setMaxConfidentialityValue(42)
                                .build())
                        .await()
                        .atMost(TIMEOUT))
                .isInstanceOfSatisfying(StatusRuntimeException.class, ex -> {
                    assertThat(ex.getStatus().getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT);
                    assertThat(ex.getStatus().getDescription()).contains("PUBLIC");
                });
    }

    @Test
    public void restGetData() {
        assertRestInvalidArgument("start", "foo", "foo");
        assertRestInvalidArgument("lastN", "-1", "lastNObservations");
        assertRestInvalidArgument("detail", "foo", "SERIES_KEYS_ONLY");
        assertRestInvalidArgument("seriesLimit", "abc", "abc");

        given().queryParam("key", "M")
                .queryParam("detail", "series_keys_only")
                .queryParam("lastN", 0)
                .when()
                .get("/sdmx-dl/v2/ECB/EXR/data")
                .then()
                .statusCode(200);
    }

    @Test
    public void restListSources() {
        given().queryParam("maxConfidentiality", "public")
                .when()
                .get("/sdmx-dl/v2/sources")
                .then()
                .statusCode(200);

        given().queryParam("maxConfidentiality", "foo")
                .when()
                .get("/sdmx-dl/v2/sources")
                .then()
                .statusCode(400)
                .contentType("application/problem+json")
                .body("reason", equalTo("INVALID_ARGUMENT"))
                .body("detail", containsString("PUBLIC"));
    }

    @Test
    public void mcpGetData() {
        try (McpAssured.McpStreamableTestClient client = McpAssured.newConnectedStreamableClient()) {
            client.when()
                    .toolsCall(
                            "getData",
                            Map.of("source", "ECB", "flow", "EXR", "start", "foo"),
                            r -> assertThat(r)
                                    .returns(true, ToolResponse::isError)
                                    .extracting(InvalidArgumentTest::firstText)
                                    .asString()
                                    .contains("foo")
                                    .doesNotContain("Exception"))
                    .toolsCall(
                            "getData",
                            Map.of("source", "ECB", "flow", "EXR", "lastN", -1),
                            r -> assertThat(r)
                                    .returns(true, ToolResponse::isError)
                                    .extracting(InvalidArgumentTest::firstText)
                                    .asString()
                                    .contains("lastNObservations"))
                    .toolsCall(
                            "getData",
                            Map.of("source", "ECB", "flow", "EXR", "key", "M", "detail", "series_keys_only"),
                            r -> assertThat(r).returns(false, ToolResponse::isError))
                    .thenAssertResults();
        }
    }

    private static WebDataRequestDto.Builder dataRequest() {
        return WebDataRequestDto.newBuilder().setSource("ECB").setFlow("EXR").setKey("M");
    }

    private void assertInvalidArgument(WebDataRequestDto.Builder request, String message) {
        assertThatThrownBy(() -> grpc.getData(request.build()).await().atMost(TIMEOUT))
                .isInstanceOfSatisfying(StatusRuntimeException.class, ex -> {
                    assertThat(ex.getStatus().getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT);
                    assertThat(ex.getStatus().getDescription()).contains(message);
                });
    }

    private static void assertRestInvalidArgument(String name, String value, String message) {
        given().queryParam("key", "M")
                .queryParam(name, value)
                .when()
                .get("/sdmx-dl/v2/ECB/EXR/data")
                .then()
                .statusCode(400)
                .contentType("application/problem+json")
                .body("reason", equalTo("INVALID_ARGUMENT"))
                .body("source", equalTo("ECB"))
                .body("detail", containsString(message));
    }

    private static String firstText(ToolResponse response) {
        return response.content().get(0).asText().text();
    }
}

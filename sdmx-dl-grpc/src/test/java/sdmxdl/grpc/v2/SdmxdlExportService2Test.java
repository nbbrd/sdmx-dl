package sdmxdl.grpc.v2;

import static io.restassured.RestAssured.given;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.startsWith;

import io.quarkus.grpc.GrpcClient;
import io.quarkus.test.junit.QuarkusTest;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

@QuarkusTest
public class SdmxdlExportService2Test {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    @GrpcClient
    SdmxWebManager grpc;

    @Test
    public void grpcListExportFormats() {
        List<ExportFormatDto> response = grpc.listExportFormats(EmptyDto.getDefaultInstance())
                .await()
                .atMost(TIMEOUT)
                .getItemsList();
        assertThat(response).extracting(ExportFormatDto::getFormat).contains("csv", "json");
        assertThat(response)
                .filteredOn(ExportFormatDto::getFormat, "csv")
                .singleElement()
                .satisfies(format -> {
                    assertThat(format.getMediaType()).isEqualTo("text/csv");
                    assertThat(format.getFileExtension()).isEqualTo("csv");
                    assertThat(format.getPropertiesList()).contains("sdmxdl.persistence.csv.ignoreHeader");
                    assertThat(format.getDescription()).isEqualTo("One row per observation, for spreadsheets");
                });
    }

    @Test
    public void grpcExportData() {
        ExportDto response = grpc.exportData(WebDataExportRequestDto.newBuilder()
                        .setRequest(WebDataRequestDto.newBuilder()
                                .setSource("ECB")
                                .setFlow("EXR")
                                .setKey("M.CHF.EUR.SP00.A"))
                        .build())
                .await()
                .atMost(TIMEOUT);
        assertThat(response.getFormat()).isEqualTo("csv");
        assertThat(response.getMediaType()).isEqualTo("text/csv");
        assertThat(response.getFileExtension()).isEqualTo("csv");
        assertThat(response.getContent().toString(UTF_8))
                .startsWith("Series,ObsAttributes,ObsPeriod,ObsValue\r\n")
                .contains("M.CHF.EUR.SP00.A");
    }

    @Test
    public void grpcExportDataWithUnknownFormat() {
        assertThatThrownBy(() -> grpc.exportData(WebDataExportRequestDto.newBuilder()
                                .setRequest(WebDataRequestDto.newBuilder()
                                        .setSource("ECB")
                                        .setFlow("EXR")
                                        .setKey("M.CHF.EUR.SP00.A"))
                                .setFormat("xlsx")
                                .build())
                        .await()
                        .atMost(TIMEOUT))
                .hasMessageContaining("INVALID_ARGUMENT");
    }

    @Test
    public void restListExportFormats() {
        given().urlEncodingEnabled(false)
                .when()
                .get("/sdmx-dl/v2/export/formats")
                .then()
                .statusCode(200)
                .body("items.format", hasItems("csv", "json"));
    }

    @Test
    public void restExportData() {
        given().urlEncodingEnabled(false)
                .queryParam("key", "M.CHF.EUR.SP00.A")
                .when()
                .get("/sdmx-dl/v2/ECB/EXR/data:export")
                .then()
                .statusCode(200)
                .contentType(startsWith("text/csv"))
                .header("Content-Disposition", equalTo("attachment; filename=\"ECB_EXR_data.csv\""))
                .body(startsWith("Series,ObsAttributes,ObsPeriod,ObsValue\r\n"));
    }

    @Test
    public void restExportDataWithoutHeader() {
        given().urlEncodingEnabled(false)
                .queryParam("key", "M.CHF.EUR.SP00.A")
                .queryParam("property", "sdmxdl.persistence.csv.ignoreHeader=true")
                .when()
                .get("/sdmx-dl/v2/ECB/EXR/data:export")
                .then()
                .statusCode(200)
                .body(startsWith("M.CHF.EUR.SP00.A,"));
    }

    @Test
    public void restExportDataAsJson() {
        given().urlEncodingEnabled(false)
                .queryParam("key", "M.CHF.EUR.SP00.A")
                .queryParam("format", "JSON")
                .when()
                .get("/sdmx-dl/v2/ECB/EXR/data:export")
                .then()
                .statusCode(200)
                .contentType(startsWith("application/json"))
                .header("Content-Disposition", containsString("ECB_EXR_data.json"));
    }

    @Test
    public void restExportDataWithUnknownFormat() {
        given().urlEncodingEnabled(false)
                .queryParam("format", "xlsx")
                .when()
                .get("/sdmx-dl/v2/ECB/EXR/data:export")
                .then()
                .statusCode(400)
                .contentType(startsWith("application/problem+json"))
                .body("detail", containsString("xlsx"));
    }

    @Test
    public void restExportDataErrors() {
        given().urlEncodingEnabled(false)
                .when()
                .get("/sdmx-dl/v2/UNKNOWN/EXR/data:export")
                .then()
                .statusCode(404)
                .contentType(startsWith("application/problem+json"));

        given().urlEncodingEnabled(false)
                .queryParam("seriesLimit", -1)
                .when()
                .get("/sdmx-dl/v2/ECB/EXR/data:export")
                .then()
                .statusCode(400)
                .contentType(startsWith("application/problem+json"));
    }
}

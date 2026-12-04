package sdmxdl.web.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SearchDocumentTest {

    private static final SearchDocument EXR = SearchDocument.builder()
            .field(SearchField.of("id", SearchFieldRole.ID, 3.0, "EXR"))
            .field(SearchField.of("name", SearchFieldRole.TITLE, 2.0, "Exchange rates"))
            .field(SearchField.of("description", SearchFieldRole.BODY, 1.0, ""))
            .field(SearchField.of("source", SearchFieldRole.CONTEXT, 1.0, "ECB"))
            .build();

    @Test
    void testGetText() {
        assertThat(EXR.getText()).isEqualTo("EXR Exchange rates ECB");
        assertThat(EXR.getText(SearchFieldRole.TITLE)).isEqualTo("Exchange rates");
        assertThat(EXR.getText(SearchFieldRole.BODY)).isEmpty();
        assertThat(SearchDocument.builder().build().getText()).isEmpty();
    }

    @Test
    void testGetContentKey() {
        assertThat(EXR.getContentKey())
                .matches("[0-9a-f]{64}")
                .isEqualTo(EXR.toBuilder().build().getContentKey());

        assertThat(SearchDocument.builder()
                        .field(SearchField.of("flowId", SearchFieldRole.ID, 4.0, "EXR"))
                        .field(SearchField.of("flowName", SearchFieldRole.TITLE, 3.0, "Exchange rates"))
                        .field(SearchField.of("source", SearchFieldRole.CONTEXT, 0.5, "ECB"))
                        .build()
                        .getContentKey())
                .describedAs("independent of names, weights and empty fields")
                .isEqualTo(EXR.getContentKey());

        assertThat(SearchDocument.builder()
                        .field(SearchField.of("id", SearchFieldRole.ID, 3.0, "EXR"))
                        .field(SearchField.of("name", SearchFieldRole.BODY, 2.0, "Exchange rates"))
                        .field(SearchField.of("source", SearchFieldRole.CONTEXT, 1.0, "ECB"))
                        .build()
                        .getContentKey())
                .describedAs("dependent on roles")
                .isNotEqualTo(EXR.getContentKey());

        assertThat(SearchDocument.builder()
                        .field(SearchField.of("a", SearchFieldRole.ID, 1.0, "A B"))
                        .build()
                        .getContentKey())
                .describedAs("unambiguous field boundaries")
                .isNotEqualTo(SearchDocument.builder()
                        .field(SearchField.of("a", SearchFieldRole.ID, 1.0, "A"))
                        .field(SearchField.of("b", SearchFieldRole.ID, 1.0, "B"))
                        .build()
                        .getContentKey());
    }
}

package sdmxdl.provider.dialects.drivers;

import static org.assertj.core.api.Assertions.atIndex;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import nbbrd.io.text.TextParser;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

public class StatCanClientImplTest {

    @Test
    public void testDataTableParseAll() throws IOException {
        TextParser<StatCanClientImpl.DataTable[]> x = TextParser.onParsingReader(StatCanClientImpl.DataTable::parseAll);

        Assertions.assertThat(
                        x.parseResource(StatCanClientImplTest.class, "statcan-datatables.json", StandardCharsets.UTF_8))
                .hasSize(2)
                .contains(
                        new StatCanClientImpl.DataTable(
                                10100001,
                                "Federal public sector employment reconciliation of Treasury Board of Canada Secretariat, Public Service Commission of Canada and Statistics Canada statistical universes, as at December 31",
                                "Emploi du secteur public fédéral rapprochement des univers statistiques du Secrétariat du Conseil du Trésor du Canada, de la Commission de la fonction publique du Canada et de Statistique Canada, au 31 décembre"),
                        atIndex(0));
    }
}

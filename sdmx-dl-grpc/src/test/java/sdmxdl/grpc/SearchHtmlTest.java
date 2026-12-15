package sdmxdl.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.bonigarcia.wdm.WebDriverManager;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import java.net.URL;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.interactions.Actions;
import org.openqa.selenium.logging.LogEntry;
import org.openqa.selenium.logging.LogType;
import org.openqa.selenium.logging.LoggingPreferences;
import org.openqa.selenium.support.ui.WebDriverWait;

/**
 * Tests search.html (SDMX-DL Search) against the in-memory manager of {@link MockedSdmxWebManagerProducer}.
 */
@QuarkusTest
class SearchHtmlTest {

    @TestHTTPResource("/")
    URL testUrl;

    private WebDriver driver;
    private WebDriverWait wait;
    private JavascriptExecutor js;

    @BeforeAll
    static void setupClass() {
        WebDriverManager.chromedriver().setup();
    }

    @BeforeEach
    void setup() {
        ChromeOptions options = new ChromeOptions();
        if ("true".equals(System.getProperty("headless", "true"))) {
            options.addArguments("--headless=new");
        }
        options.addArguments(
                "--no-sandbox",
                "--disable-dev-shm-usage",
                "--disable-gpu",
                "--window-size=1920,1080",
                "--force-prefers-reduced-motion",
                "--use-mock-keychain",
                "--password-store=basic",
                "--no-first-run",
                "--disable-background-networking",
                "--disable-component-update",
                "--disable-sync",
                "--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE " + testUrl.getHost());
        LoggingPreferences logs = new LoggingPreferences();
        logs.enable(LogType.BROWSER, Level.ALL);
        options.setCapability("goog:loggingPrefs", logs);
        driver = new ChromeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(15));
        js = (JavascriptExecutor) driver;
    }

    @AfterEach
    void teardown() {
        if (driver != null) {
            driver.quit();
        }
    }

    private void open(String query) {
        driver.get(testUrl + "search.html" + query);
        waitFor("typeof state === 'object' && state.sources.length > 0");
    }

    private Object eval(String expression) {
        return js.executeScript("return " + expression);
    }

    private String text(String expression) {
        return String.valueOf(eval(expression));
    }

    private void waitFor(String condition) {
        wait.until(d -> Boolean.TRUE.equals(js.executeScript("return !!(" + condition + ")")));
    }

    private void search(String text) {
        WebElement input = driver.findElement(By.id("q"));
        input.clear();
        input.sendKeys(text);
        js.executeScript("runSearch()");
        waitFor("document.querySelector('#results .result')");
    }

    private void pressKey(CharSequence key) {
        js.executeScript("document.activeElement.blur()");
        new Actions(driver).sendKeys(key).perform();
    }

    private void openExchangeRates() {
        open("?source=ECB&flow=EXR");
        waitFor("document.querySelectorAll('#dimensions [data-dimension]').length === 5");
        waitFor("document.getElementById('match-count').textContent === '2'");
    }

    @Test
    @DisplayName("Landing screen loads its resources and sources without errors")
    void testLanding() {
        open("");

        assertThat(eval("document.body.classList.contains('landing')")).isEqualTo(true);
        assertThat(text("document.getElementById('hero-subtitle').textContent"))
                .isEqualTo("One search across 3 statistical sources");
        assertThat(eval("[...document.querySelectorAll('#scope-menu input')].map(o => o.value).join(',')"))
                .isEqualTo("BBK,ECB,ESTAT");
        assertThat(text("document.getElementById('scope-label').textContent")).isEqualTo("All sources");
        assertThat(eval("getComputedStyle(document.getElementById('crumbbar')).display"))
                .isEqualTo("none");

        List<String> errors = driver.manage().logs().get(LogType.BROWSER).getAll().stream()
                .filter(entry -> entry.getLevel().intValue() >= Level.SEVERE.intValue())
                .map(LogEntry::getMessage)
                .filter(message -> !message.contains("favicon"))
                .collect(Collectors.toList());
        assertThat(errors).isEmpty();
    }

    @Test
    @DisplayName("Search lists datasets of all sources with facets, then filters by source")
    void testSearchResults() {
        open("");
        search("exchange");

        assertThat(eval("document.body.classList.contains('landing')")).isEqualTo(false);
        assertThat(eval("window.location.search")).isEqualTo("?q=exchange");
        assertThat(eval("document.querySelectorAll('#results .result').length"))
                .isEqualTo(eval("state.search.items.length"));
        assertThat(text("state.search.items.map(e => e.source + '/' + e.flow.ref).join(' ')"))
                .contains("ECB/ECB,EXR,1.0")
                .contains("BBK/BBK,BBEX3,1.0");
        assertThat(eval("document.querySelector('#results mark').textContent.toLowerCase()"))
                .isEqualTo("exchange");
        assertThat(eval("document.querySelectorAll('#facet-source .form-check').length"))
                .isEqualTo(eval("new Set(state.search.items.map(e => e.source)).size"));

        js.executeScript("toggleSourceFacet('BBK', true)");
        assertThat(eval("document.querySelectorAll('#results .result').length")).isEqualTo(1L);
        assertThat(eval("document.querySelector('#results .source-ref').textContent"))
                .isEqualTo("BBK");

        assertThat(eval("JSON.parse(localStorage.getItem('sdmxdl-search-recents'))[0]"))
                .isEqualTo("exchange");
    }

    @Test
    @DisplayName("Slow sources are searched again in the background and their results are offered without reordering")
    void testSlowSources() {
        open("");
        stubSlowSource("new Promise(resolve => window.releaseSlow = resolve).then(() => real(url, options))");
        search("exchange");

        assertThat(eval("state.search.items.some(e => e.source === 'BBK')")).isEqualTo(false);
        assertThat(eval("flowTimeouts[0]")).isEqualTo("3000");
        waitFor("flowTimeouts.length === 2");
        assertThat(text("document.getElementById('search-status').textContent"))
                .contains("1 slow source")
                .contains("BBK");
        assertThat(eval("document.getElementById('search-progress-bar').style.width"))
                .isNotEqualTo("");
        assertThat(eval("document.getElementById('failures').textContent")).isEqualTo("");

        js.executeScript("releaseSlow()");
        waitFor("document.querySelector('#search-status .alert')");
        assertThat(text("document.getElementById('search-status').textContent")).contains("1 more dataset from BBK");
        assertThat(eval("state.search.items.some(e => e.source === 'BBK')")).isEqualTo(false);

        js.executeScript("applySearchUpdate()");
        assertThat(eval("state.search.items.some(e => e.source === 'BBK')")).isEqualTo(true);
        assertThat(eval("document.querySelectorAll('#results .result').length"))
                .isEqualTo(eval("state.search.items.length"));
        assertThat(eval("document.getElementById('search-status').textContent.trim()"))
                .isEqualTo("");
    }

    @Test
    @DisplayName("Stopping a search keeps the results of the fast sources and reports the slow ones")
    void testStopSearch() {
        open("");
        stubSlowSource(
                "new Promise((resolve, reject) => options.signal.addEventListener('abort', () => reject(new DOMException('Stopped', 'AbortError'))))");
        search("exchange");
        waitFor("flowTimeouts.length === 2");

        js.executeScript("stopSearch()");
        waitFor("!document.querySelector('#search-status .search-progress')");
        assertThat(eval("document.querySelectorAll('#results .result').length"))
                .isEqualTo(eval("state.search.items.length"));
        assertThat(eval("state.search.items.length")).isNotEqualTo(0L);
        assertThat(text("document.getElementById('failures').textContent")).contains("BBK did not answer in time");

        js.executeScript("window.getJSON = realGetJSON; document.querySelector('#failures .retry-btn').click()");
        waitFor("state.search.items.some(e => e.source === 'BBK')");
        waitFor("!state.search.busy");
        assertThat(eval("document.getElementById('failures').textContent.trim()"))
                .isEqualTo("");
    }

    /**
     * Makes BBK time out on the first search pass, then answers the second pass with the given promise.
     */
    private void stubSlowSource(String secondPass) {
        js.executeScript("""
                window.flowTimeouts = [];
                const real = getJSON;
                window.realGetJSON = real;
                window.getJSON = async (url, options) => {
                    if (!url.includes('/flows?')) return real(url, options);
                    flowTimeouts.push(new URL(url).searchParams.get('timeout'));
                    if (flowTimeouts.length > 1) return %s;
                    const result = await real(url, options);
                    const kept = result.items.map((entry, index) => index).filter(index => result.items[index].source !== 'BBK');
                    return {
                        items: kept.map(index => result.items[index]),
                        scores: kept.map(index => result.scores[index]),
                        total: kept.length,
                        failures: [{ source: 'BBK', reason: 'UPSTREAM_TIMEOUT', message: 'No answer within PT3S' }]
                    };
                };""".replace("%s", secondPass));
    }

    @Test
    @DisplayName("Peek structure loads the dimensions of a result on demand")
    void testPeekStructure() {
        open("?q=exchange&scope=ECB");
        waitFor("document.querySelector('#results .result')");
        assertThat(eval("!!document.querySelector('#nav-search #q')")).isEqualTo(true);
        waitFor("document.querySelector('.hero').getBoundingClientRect().height === 0");

        assertThat(eval("document.querySelectorAll('#results .result').length")).isEqualTo(1L);
        js.executeScript("peekStructure(0)");
        waitFor("document.querySelectorAll('#peek-0 .badge').length === 5");
        assertThat(eval("document.querySelector('#peek-0 .badge').textContent")).isEqualTo("Frequency");
    }

    @Test
    @DisplayName("Suggestions offer to open a typed dataset reference")
    void testSuggestions() {
        open("");
        WebElement input = driver.findElement(By.id("q"));
        input.sendKeys("ECB/EXR/M.CHF.EUR.SP00.A");
        waitFor("!document.getElementById('suggest').classList.contains('d-none')");
        assertThat(text("document.querySelector('#suggest .list-group-item-action').textContent"))
                .contains("ECB/EXR");

        input.sendKeys(Keys.ARROW_DOWN, Keys.ENTER);
        waitFor("state.view === 'dataset'");
        waitFor("document.getElementById('match-count').textContent === '1'");
        assertThat(eval("datasetKey()")).isEqualTo("M.CHF.EUR.SP00.A");
    }

    @Test
    @DisplayName("Opening a result shows the dataset with dimensions, availability and series")
    void testOpenResult() {
        open("");
        search("exchange rates");
        js.executeScript("openResult(state.search.items.findIndex(e => e.source === 'ECB'))");
        waitFor("document.getElementById('match-count').textContent === '2'");

        assertThat(eval("document.getElementById('dataset-name').textContent")).isEqualTo("Exchange Rates");
        assertThat(eval("document.querySelectorAll('#series tr.series-row').length"))
                .isEqualTo(2L);
        assertThat(eval("document.querySelector('#series tr.series-row .fw-semibold').textContent"))
                .isEqualTo("Swiss franc/Euro");
        assertThat(eval("new URLSearchParams(window.location.search).get('flow')"))
                .isEqualTo("ECB,EXR,1.0");

        driver.navigate().back();
        waitFor("state.view === 'search'");
        waitFor("document.querySelector('#results .result')");
    }

    @Test
    @DisplayName("Picking codes narrows the key, the availability and the series")
    void testNarrowDown() {
        openExchangeRates();

        js.executeScript("toggleDimension(1)");
        waitFor("document.querySelectorAll('#code-list-1 input[disabled]').length === 10");
        waitFor("document.querySelectorAll('#code-list-1 .code-count').length > 0");
        assertThat(eval("codeCountOf(1, 'CHF')")).isEqualTo(1L);
        js.executeScript("pickCode(1, 'CHF', true)");
        waitFor("document.getElementById('match-count').textContent === '1'");

        assertThat(eval("datasetKey()")).isEqualTo(".CHF...");
        assertThat(eval("document.getElementById('total-count').textContent")).isEqualTo("2");
        assertThat(eval("new URLSearchParams(window.location.search).get('key')"))
                .isEqualTo(".CHF...");
        assertThat(eval("document.querySelectorAll('#keybar .key-part:not(.wild)').length"))
                .isEqualTo(1L);

        js.executeScript("findCodes('yen')");
        assertThat(eval("document.querySelectorAll('#code-hits a').length")).isEqualTo(2L);

        js.executeScript("resetDimensions()");
        waitFor("document.getElementById('match-count').textContent === '2'");
        assertThat(eval("datasetKey()")).isEqualTo("....");
    }

    @Test
    @DisplayName("Series drawer shows observations, dimensions, a chart and a script")
    void testSeriesDrawer() {
        open("?source=ECB&flow=EXR&key=M.CHF.EUR.SP00.A&series=M.CHF.EUR.SP00.A");
        waitFor("document.getElementById('drawer').classList.contains('open')");
        waitFor("document.querySelectorAll('#obs-body tr').length === 312");

        assertThat(eval("document.getElementById('series-title').textContent")).isEqualTo("Swiss franc/Euro");
        assertThat(eval("document.querySelector('#obs-body td').textContent")).isEqualTo("2024-12");
        assertThat(eval("document.querySelector('#obs-body td:last-child').textContent"))
                .isEqualTo("");
        assertThat(eval("document.querySelectorAll('#series-kpis .col-6').length"))
                .isEqualTo(4L);
        assertThat(text("document.getElementById('dimension-list').textContent"))
                .contains("Swiss franc");
        waitFor("document.querySelector('#series-chart.js-plotly-plot')");

        js.executeScript("showSeriesTab('use')");
        waitFor("document.getElementById('snippet').textContent.includes('M.CHF.EUR.SP00.A')");
        assertThat(eval("document.querySelector('#script-languages .active').textContent"))
                .isEqualTo("python");

        waitFor("!document.getElementById('series-download-toggle').hidden");
        assertThat(
                        eval(
                                "[...document.querySelectorAll('#series-download-menu .export-item')].map(a => a.dataset.format)"))
                .asList()
                .contains("csv", "json");
        assertThat(
                        text(
                                "document.querySelector('#series-download-menu .export-item[data-format=\"csv\"]').textContent"))
                .contains("One row per observation");
        assertThat(eval("document.getElementById('series-download-btn').getAttribute('onclick')"))
                .isEqualTo("downloadSeriesExport('csv')");

        js.executeScript("const menu = document.getElementById('series-download-menu');"
                + " menu.insertAdjacentHTML('beforeend', menu.innerHTML.repeat(10));"
                + " bootstrap.Dropdown.getOrCreateInstance(document.getElementById('series-download-toggle')).show();");
        waitFor("document.getElementById('series-download-menu').classList.contains('show')");
        assertThat(eval("(() => { const menu = document.getElementById('series-download-menu');"
                        + " const rect = menu.getBoundingClientRect();"
                        + " return rect.top >= 0 && rect.bottom <= window.innerHeight"
                        + " && menu.scrollHeight > menu.clientHeight; })()"))
                .describedAs("Long export menu fits in the window and scrolls")
                .isEqualTo(true);
        js.executeScript("bootstrap.Dropdown.getInstance(document.getElementById('series-download-toggle')).hide();");
        assertThat(text("(() => { const xhr = new XMLHttpRequest();"
                        + " xhr.open('GET', exportDataUrl(state.dataset.source, state.dataset.flow, {key: state.series.key}, 'csv'), false);"
                        + " xhr.send(); return xhr.status + ' ' + xhr.responseText; })()"))
                .startsWith("200 Series,ObsAttributes,ObsPeriod,ObsValue")
                .contains("M.CHF.EUR.SP00.A");

        js.executeScript("closeSeries()");
        assertThat(eval("document.getElementById('drawer').classList.contains('open')"))
                .isEqualTo(false);
        assertThat(eval("new URLSearchParams(window.location.search).get('series')"))
                .isNull();
        js.executeScript("reopenSeries()");
        waitFor("document.getElementById('drawer').classList.contains('open')");
    }

    @Test
    @DisplayName("Series can be added to the comparison, which persists across reloads")
    void testCompare() {
        open("?source=ECB&flow=EXR&series=M.CHF.EUR.SP00.A");
        waitFor("state.series && state.series.obs");
        js.executeScript("toggleCompare()");
        js.executeScript("openSeries('M.USD.EUR.SP00.A')");
        waitFor("state.series && state.series.obs");
        js.executeScript("toggleCompare()");
        assertThat(eval("document.getElementById('compare-badge').textContent")).isEqualTo("2");

        js.executeScript("showCompare()");
        waitFor("document.querySelector('#compare-chart.js-plotly-plot')");
        assertThat(eval("document.querySelectorAll('#compare-list .list-group-item').length"))
                .isEqualTo(2L);
        assertThat(eval("window.location.search")).isEqualTo("?view=compare");

        driver.navigate().refresh();
        waitFor("document.querySelectorAll('#compare-list .list-group-item').length === 2");
        js.executeScript("removeCompare(0)");
        assertThat(eval("document.getElementById('compare-badge').textContent")).isEqualTo("1");
    }

    @Test
    @DisplayName("Favorite datasets and recent searches show up on the landing screen")
    void testFavoritesAndRecents() {
        openExchangeRates();
        js.executeScript("toggleFavorite()");
        assertThat(text("document.getElementById('favorite-icon').className")).contains("bi-star-fill");

        open("?q=unemployment");
        waitFor("document.querySelector('#results .result')");
        js.executeScript("goHome()");

        assertThat(eval("document.body.classList.contains('landing')")).isEqualTo(true);
        assertThat(eval("!!document.querySelector('#hero-search #q')")).isEqualTo(true);
        assertThat(text("document.querySelector('#favorites .item').textContent"))
                .contains("Exchange Rates");
        assertThat(text("document.querySelector('#recents .item').textContent")).contains("unemployment");

        js.executeScript("openFavorite(0)");
        waitFor("state.view === 'dataset' && document.getElementById('match-count').textContent === '2'");
    }

    @Test
    @DisplayName("Restricted sources are grouped apart and flagged in the selector and the results")
    void testRestrictedSources() {
        open("?q=exchange");
        waitFor("document.querySelector('#results .result')");
        assertThat(text("document.querySelector('#scope-menu .scope-all').textContent.trim()"))
                .isEqualTo("All sources");
        assertThat(eval("document.querySelectorAll('#scope-menu .dropdown-header').length"))
                .isEqualTo(0L);

        js.executeScript("state.sources.find(s => s.id === 'ECB').confidentiality = 'CONFIDENTIAL';"
                + "renderSources(); renderResults();");

        assertThat(text("document.querySelector('#scope-menu .scope-all').textContent.trim()"))
                .isEqualTo("All public sources");
        assertThat(text("document.querySelector('#scope-menu .restricted input').value"))
                .isEqualTo("ECB");
        assertThat(eval("!!document.querySelector('#results .source-tile.restricted .bi-lock-fill')"))
                .isEqualTo(true);
        assertThat(eval("!!document.querySelector('#facet-source .bi-lock-fill')"))
                .isEqualTo(true);

        js.executeScript("setScope('ECB')");
        assertThat(eval("document.getElementById('scope').classList.contains('scope-restricted')"))
                .isEqualTo(true);
        assertThat(text("document.getElementById('scope').title")).contains("CONFIDENTIAL");
    }

    @Test
    @DisplayName("Several sources can be selected and the selection persists across reloads")
    void testMultiSourceScope() {
        open("");
        driver.findElement(By.id("scope")).click();
        driver.findElement(By.cssSelector("#scope-menu input[value='ECB']")).click();
        driver.findElement(By.cssSelector("#scope-menu input[value='BBK']")).click();
        assertThat(text("document.getElementById('scope-label').textContent")).isEqualTo("ECB +1");

        driver.findElement(By.id("q")).click();
        waitFor("state.view === 'search' && state.search.scope === 'ECB,BBK'");
        assertThat(eval("new URLSearchParams(window.location.search).get('scope')"))
                .isEqualTo("ECB,BBK");

        open("");
        assertThat(eval("getScope()")).isEqualTo("ECB,BBK");
        assertThat(eval("[...document.querySelectorAll('#scope-menu input:checked')].map(o => o.value).join(',')"))
                .isEqualTo("BBK,ECB");

        js.executeScript("setScope('')");
        open("");
        assertThat(text("document.getElementById('scope-label').textContent")).isEqualTo("All sources");
    }

    @Test
    @DisplayName("Dataset description is shown as plain text and series show a loading state")
    void testDatasetDescriptionAndLoading() {
        openExchangeRates();
        js.executeScript("state.dataset.description = '<p>Rates &amp; <b>spreads</b></p>&lt;br&gt;daily';"
                + " renderDatasetHeader();");
        assertThat(text("document.getElementById('dataset-description').textContent"))
                .isEqualTo("Rates & spreads daily");

        js.executeScript("window.slowData = new Promise(resolve => window.releaseData = resolve);"
                + " const original = getJSON;"
                + " window.getJSON = async (url, ...rest) => { if (url.includes('/data')) await window.slowData; return original(url, ...rest); };"
                + " refreshDataset();");
        waitFor("document.querySelector('#series .skeleton')");
        assertThat(text("document.getElementById('series').textContent"))
                .contains("Loading series")
                .doesNotContain("No series");

        js.executeScript("window.releaseData()");
        waitFor("document.querySelectorAll('#series tr.series-row').length === 2");
    }

    @Test
    @DisplayName("Series drawer keeps its actions visible above long content")
    void testDrawerActionsVisible() {
        open("?source=ECB&flow=EXR&key=M.CHF.EUR.SP00.A&series=M.CHF.EUR.SP00.A");
        waitFor("document.querySelectorAll('#obs-body tr').length === 312");
        js.executeScript("showSeriesTab('dims')");
        js.executeScript("document.getElementById('dimension-list').style.minHeight = '3000px'");
        assertThat(
                        eval(
                                "document.getElementById('drawer-actions').getBoundingClientRect().bottom <= window.innerHeight"))
                .isEqualTo(true);
    }

    @Test
    @DisplayName("Series KPIs highlight their observation and only the observation table scrolls")
    void testSeriesKpisAndLayout() {
        ((ChromeDriver) driver)
                .executeCdpCommand(
                        "Emulation.setDeviceMetricsOverride",
                        Map.of("width", 1920, "height", 1080, "deviceScaleFactor", 1, "mobile", false));
        open("?source=ECB&flow=EXR&key=M.CHF.EUR.SP00.A&series=M.CHF.EUR.SP00.A");
        waitFor("document.querySelectorAll('#obs-body tr').length === 312");
        waitFor("document.querySelector('#series-chart.js-plotly-plot')");

        assertThat(eval("document.querySelectorAll('#series-kpis .kpi-obs').length"))
                .isEqualTo(3L);
        new Actions(driver)
                .moveToElement(driver.findElement(By.cssSelector("#series-kpis .kpi-obs")))
                .perform();
        waitFor("document.getElementById('series-chart').data[1].x.length === 1");
        assertThat(eval("document.getElementById('series-chart').data[1].x[0]"))
                .isEqualTo(eval("periodStartOf(sortedObs(state.series).at(-1).period)"));
        js.executeScript("highlightObs(-1)");
        assertThat(eval("document.getElementById('series-chart').data[1].x.length"))
                .isEqualTo(0L);

        assertThat(
                        eval(
                                "(() => { const d = document.getElementById('drawer'); return d.scrollHeight <= d.clientHeight; })()"))
                .isEqualTo(true);
        assertThat(
                        eval(
                                "(() => { const o = document.querySelector('.obs-table'); return o.scrollHeight > o.clientHeight; })()"))
                .isEqualTo(true);

        ((ChromeDriver) driver)
                .executeCdpCommand(
                        "Emulation.setDeviceMetricsOverride",
                        Map.of("width", 1920, "height", 600, "deviceScaleFactor", 1, "mobile", false));
        waitFor("document.getElementById('drawer').scrollHeight > document.getElementById('drawer').clientHeight");
    }

    @Test
    @DisplayName("Series drawer steps through the list, expands, copies its link and transforms its chart")
    void testDrawerNavigationAndChartTools() {
        open("?source=ECB&flow=EXR&series=M.CHF.EUR.SP00.A");
        waitFor("document.querySelector('#series-chart.js-plotly-plot')");
        assertThat(text("document.getElementById('series-position').textContent"))
                .isEqualTo("1 / 2");
        assertThat(eval("document.getElementById('prev-series-btn').disabled")).isEqualTo(true);

        js.executeScript("window.copied = null; window.copyToClipboard = text => copied = text; copyLink()");
        assertThat(eval("copied")).isEqualTo(eval("window.location.href"));

        pressKey(Keys.ARROW_DOWN);
        waitFor("state.series.key === 'M.USD.EUR.SP00.A'");
        assertThat(text("document.getElementById('series-position').textContent"))
                .isEqualTo("2 / 2");
        assertThat(eval("document.getElementById('next-series-btn').disabled")).isEqualTo(true);

        pressKey("f");
        assertThat(eval("document.getElementById('drawer').classList.contains('expanded')"))
                .isEqualTo(true);

        waitFor("state.series.obs && document.querySelector('#series-chart.js-plotly-plot')");
        js.executeScript("setChartTransform('change')");
        waitFor("document.getElementById('series-chart').data[0].type === 'bar'");
        assertThat(eval("document.getElementById('chart-log').disabled")).isEqualTo(true);
        assertThat(eval("document.getElementById('series-chart').data[0].y[0]")).isNull();

        js.executeScript("setChartTransform('yoy')");
        assertThat(eval("chartValuesOf([{period: '2020-01-01T00:00:00/P1M', value: 100},"
                        + " {period: '2021-01-01T00:00:00/P1M', value: 110}])"))
                .asList()
                .containsExactly(null, 10L);
        js.executeScript("setChartTransform('level'); setChartLog(true)");
        waitFor("document.getElementById('series-chart').layout.yaxis.type === 'log'");
    }

    @Test
    @DisplayName("Compared series can be rebased to 100 at their first common period")
    void testCompareRebase() {
        open("");
        assertThat(eval("rebaseValuesOf(["
                        + "[{period: '2020-01-01T00:00:00/P1Y', value: 50}, {period: '2021-01-01T00:00:00/P1Y', value: 80}],"
                        + "[{period: '2021-01-01T00:00:00/P1Y', value: 200}], []])"))
                .asList()
                .containsExactly(80L, 200L, null);
    }

    @Test
    @DisplayName("Keyboard shortcuts open the help and the focused result")
    void testKeyboardHelpAndFocus() {
        open("");
        pressKey("?");
        // Bootstrap handles Escape on the modal itself, which gets the focus once fully shown
        waitFor("document.getElementById('help-modal').contains(document.activeElement)");
        new Actions(driver).sendKeys(Keys.ESCAPE).perform();
        waitFor("!document.getElementById('help-modal').classList.contains('show')");

        search("exchange rates");
        js.executeScript("document.querySelector('#results .result').focus()");
        driver.switchTo().activeElement().sendKeys(Keys.ENTER);
        waitFor("state.view === 'dataset'");
    }

    @Test
    @DisplayName("Highlighting ignores case and accents and tolerates typos like the search")
    void testHighlight() {
        open("");
        assertThat(eval("highlight('Crédit aux Ménages', 'credit menage')"))
                .isEqualTo("<mark>Crédit</mark> aux <mark>Ménages</mark>");
        assertThat(eval("highlight('Exchange rates', 'echange rate')"))
                .isEqualTo("<mark>Exchange</mark> <mark>rates</mark>");
        assertThat(eval("highlight('Interest dates', 'rates')")).isEqualTo("Interest dates");
        assertThat(eval("highlight('<b>rate</b>', 'rate')")).isEqualTo("&lt;b&gt;<mark>rate</mark>&lt;/b&gt;");
        assertThat(eval("matchesQuery('Exchange rates', 'echange')")).isEqualTo(true);
    }

    @Test
    @DisplayName("Filters move to a slide-in panel on small screens")
    void testMobileFilters() {
        driver.manage().window().setSize(new org.openqa.selenium.Dimension(400, 900));
        open("");
        search("exchange");
        assertThat(eval("document.getElementById('refine-panel').getBoundingClientRect().right <= 0"
                        + " || getComputedStyle(document.getElementById('refine-panel')).visibility === 'hidden'"))
                .isEqualTo(true);
        driver.findElement(By.id("refine-btn")).click();
        waitFor("document.getElementById('refine-panel').classList.contains('show')");
        js.executeScript("document.querySelector('#facet-source input').click()");
        waitFor("!document.getElementById('refine-count').hidden");
        assertThat(text("document.getElementById('refine-count').textContent")).isEqualTo("1");
    }
}

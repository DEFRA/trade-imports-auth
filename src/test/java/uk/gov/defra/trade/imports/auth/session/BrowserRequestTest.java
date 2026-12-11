package uk.gov.defra.trade.imports.auth.session;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class BrowserRequestTest {

  private static final String BROWSER_ACCEPT =
      "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8";

  @ParameterizedTest
  @ValueSource(strings = {"none", "same-origin"})
  void isOwnPageLoad_shouldBeTrue_forANavigationToADocumentFromNoneOrTheSameOriginThatAcceptsHtml(
      String fetchSite) {
    assertThat(new BrowserRequest(fetchSite, "navigate", "document", BROWSER_ACCEPT).isOwnPageLoad())
        .isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"TEXT/HTML", "application/json, text/html;q=0.1", " text/html ; level=1"})
  void isOwnPageLoad_shouldBeTrue_whenAcceptNamesHtmlInAnyCaseOrPlace(String accept) {
    assertThat(new BrowserRequest("none", "navigate", "document", accept).isOwnPageLoad()).isTrue();
  }

  @ParameterizedTest
  @CsvSource({
    "same-site, navigate, document",
    "cross-site, navigate, document",
    "none, cors, document",
    "none, no-cors, document",
    "none, navigate, iframe",
    "none, navigate, empty"
  })
  void isOwnPageLoad_shouldBeFalse_whenTheFetchSiteIsNotNoneOrSameOriginOrItIsNotANavigationToADocument(
      String fetchSite, String fetchMode, String fetchDest) {
    assertThat(new BrowserRequest(fetchSite, fetchMode, fetchDest, BROWSER_ACCEPT).isOwnPageLoad())
        .isFalse();
  }

  @ParameterizedTest
  @CsvSource(
      nullValues = "null",
      value = {
        "null, navigate, document",
        "none, null, document",
        "none, navigate, null"
      })
  void isOwnPageLoad_shouldBeFalse_whenAFetchMetadataHeaderIsMissing(
      String fetchSite, String fetchMode, String fetchDest) {
    assertThat(new BrowserRequest(fetchSite, fetchMode, fetchDest, BROWSER_ACCEPT).isOwnPageLoad())
        .isFalse();
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "application/json", "*/*", "text/htmlx", "application/xhtml+xml"})
  void isOwnPageLoad_shouldBeFalse_whenAcceptDoesNotNameHtml(String accept) {
    assertThat(new BrowserRequest("none", "navigate", "document", accept).isOwnPageLoad())
        .isFalse();
  }
}

package uk.gov.defra.trade.imports.auth.idm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static uk.gov.defra.trade.imports.auth.idm.FakeIdm.idmSettingsAsConfiguration;

import java.net.URI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class IdmPropertiesTest {

  private static IdmProperties boundWithBrowserFacingOrigin(String browserFacingOrigin) {
    return new Binder(
            new MapConfigurationPropertySource(idmSettingsAsConfiguration(browserFacingOrigin)))
        .bind("idm", IdmProperties.class)
        .get();
  }

  @Test
  void binding_shouldLeaveNoBrowserFacingOrigin_whenTheSettingIsEmpty() {
    assertThat(boundWithBrowserFacingOrigin("").browserFacingOrigin()).isNull();
  }

  @Test
  void binding_shouldParseTheBrowserFacingOrigin_whenTheSettingIsAnOrigin() {
    assertThat(boundWithBrowserFacingOrigin("http://localhost:3200").browserFacingOrigin())
        .isEqualTo(URI.create("http://localhost:3200"));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "localhost:3200x",
        "http://localhost:3200/path",
        "/just-a-path",
        "http://localhost:3200?x=1",
        "http://localhost:3200#top",
        "http://user@localhost:3200"
      })
  void binding_shouldRefuseTheSetting_whenTheBrowserFacingOriginIsNotAnOrigin(String setting) {
    assertThatThrownBy(() -> boundWithBrowserFacingOrigin(setting))
        .isInstanceOf(BindException.class)
        .rootCause()
        .hasMessageStartingWith("idm.browser-facing-origin must be an origin");
  }
}

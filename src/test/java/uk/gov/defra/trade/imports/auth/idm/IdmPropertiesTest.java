package uk.gov.defra.trade.imports.auth.idm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class IdmPropertiesTest {

  private static IdmProperties boundWithBrowserFacingOrigin(String browserFacingOrigin) {
    Map<String, String> settings = new HashMap<>();
    settings.put("idm.discovery-url", "http://idm.test/discovery");
    settings.put("idm.browser-facing-origin", browserFacingOrigin);
    settings.put("idm.client-id", "client-1");
    settings.put("idm.client-secret", "client-secret-1");
    settings.put("idm.service-id", "service-1");
    settings.put("idm.policy", "b2c_1a_signupsignin");
    settings.put("idm.redirect-url", "http://localhost:3004/auth/next/callback");
    settings.put("idm.metadata-cache-ttl", "PT5M");
    return new Binder(new MapConfigurationPropertySource(settings))
        .bind("idm", IdmProperties.class)
        .get();
  }

  @Test
  void binding_shouldLeaveNoBrowserFacingOrigin_whenTheSettingIsEmpty() {
    assertThat(boundWithBrowserFacingOrigin("").browserFacingOriginIfSet()).isEmpty();
  }

  @Test
  void binding_shouldParseTheBrowserFacingOrigin_whenTheSettingIsAnOrigin() {
    assertThat(boundWithBrowserFacingOrigin("http://localhost:3200").browserFacingOriginIfSet())
        .contains(URI.create("http://localhost:3200"));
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

package ru.campus.portal.config;

import java.util.List;
import java.util.Locale;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

@Configuration
public class LocalizationConfig {
    @Bean(name = "messageSource")
    MessageSource messageSource() { return PortalMessages.SOURCE; }

    @Bean
    LocaleResolver localeResolver() {
        var resolver = new AcceptHeaderLocaleResolver();
        resolver.setDefaultLocale(PortalMessages.DEFAULT);
        resolver.setSupportedLocales(List.of(PortalMessages.DEFAULT, Locale.forLanguageTag("en-US"), Locale.forLanguageTag("ky-KG")));
        return resolver;
    }
}

package ru.campus.portal.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.List;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

public final class PortalMessages {
    private PortalMessages() {}
    public static final Locale DEFAULT = Locale.forLanguageTag("ru-RU");
    public static final ResourceBundleMessageSource SOURCE = source();
    private static ResourceBundleMessageSource source() {
        var source = new ResourceBundleMessageSource();
        source.setBasename("messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        return source;
    }
    public static Locale locale() {
        return LocaleContextHolder.getLocaleContext() == null ? DEFAULT : LocaleContextHolder.getLocale();
    }
    public static String get(String key) {
        return SOURCE.getMessage(key, null, key, locale());
    }
    public static Locale requestedLocale(String header) {
        if (header == null) return DEFAULT;
        try {
            var match = Locale.lookup(Locale.LanguageRange.parse(header), List.of(DEFAULT,
                    Locale.forLanguageTag("en-US"), Locale.forLanguageTag("ky-KG")));
            return match == null ? DEFAULT : match;
        } catch (IllegalArgumentException invalid) { return DEFAULT; }
    }
    public static String translate(String original) { return translate(original, locale()); }
    public static String translate(String original, Locale locale) {
        if (original == null) return get("faq.validation");
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(original.getBytes(StandardCharsets.UTF_8));
            String key = "msg." + HexFormat.of().formatHex(digest).substring(0, 24);
            return SOURCE.getMessage(key, null, original, locale);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}

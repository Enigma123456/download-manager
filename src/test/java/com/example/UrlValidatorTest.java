package com.example;

import com.example.util.UrlValidator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class UrlValidatorTest {

    @Test
    public void acceptsHttpAndHttps() {
        assertTrue(UrlValidator.isValid("http://example.com/file.zip"));
        assertTrue(UrlValidator.isValid("https://example.com/file.zip?x=1"));
        assertTrue(UrlValidator.isValid("  https://example.com/a  "));
    }

    @Test
    public void rejectsOtherProtocolsAndGarbage() {
        assertFalse(UrlValidator.isValid("ftp://example.com/file"));
        assertFalse(UrlValidator.isValid("www.example.com/file"));
        assertFalse(UrlValidator.isValid("https://"));
        assertFalse(UrlValidator.isValid("https://exa mple.com"));
        assertFalse(UrlValidator.isValid(""));
        assertFalse(UrlValidator.isValid(null));
    }
}

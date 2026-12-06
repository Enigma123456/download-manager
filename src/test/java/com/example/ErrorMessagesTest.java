package com.example;

import com.example.util.ErrorMessages;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;

import javax.net.ssl.SSLHandshakeException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ErrorMessagesTest {

    @Test
    public void translatesNetworkErrors() {
        assertTrue(ErrorMessages.describe(new SocketTimeoutException("Connect timed out")).contains("підключитися"));
        assertTrue(ErrorMessages.describe(new SocketTimeoutException("Read timed out")).contains("зависло"));
        assertTrue(ErrorMessages.describe(new ConnectException("Connection refused: getsockopt")).contains("відмовив"));
        assertTrue(ErrorMessages.describe(new UnknownHostException("nohost.example")).contains("знайти сервер"));
        assertTrue(ErrorMessages.describe(new SSLHandshakeException("bad cert")).contains("HTTPS"));
        assertEquals("З'єднання розірвано сервером", ErrorMessages.describe(new SocketException("Connection reset by peer")));
        assertEquals("З'єднання перервано", ErrorMessages.describe(new SocketException("Socket closed")));
    }

    @Test
    public void translatesFileErrors() {
        assertTrue(ErrorMessages.describe(new AccessDeniedException("C:/x")).contains("Немає доступу"));
        assertEquals("Недостатньо місця на диску",
                ErrorMessages.describe(new FileSystemException("C:/x", null, "There is not enough space on the disk")));
    }

    @Test
    public void keepsOwnMessagesAndFallsBackToClassName() {
        assertEquals("Забагато перенаправлень", ErrorMessages.describe(new IOException("Забагато перенаправлень")));
        assertEquals("IOException", ErrorMessages.describe(new IOException()));
    }

    @Test
    public void httpCodes() {
        assertTrue(ErrorMessages.http(404).contains("404"));
        assertTrue(ErrorMessages.http(403).contains("заборонено"));
        assertTrue(ErrorMessages.http(503).contains("сервера"));
        assertTrue(ErrorMessages.http(429).contains("обмежив"));
        assertEquals("Сервер повернув HTTP 418", ErrorMessages.http(418));
    }
}

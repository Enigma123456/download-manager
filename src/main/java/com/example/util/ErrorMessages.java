package com.example.util;

import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;
import java.nio.file.InvalidPathException;
import java.util.Locale;
import javax.net.ssl.SSLException;

public final class ErrorMessages {
    private ErrorMessages() {}

    public static String describe(Throwable e) {
        if (e instanceof SocketTimeoutException) {
            return lower(e.getMessage()).contains("connect")
                    ? "Не вдалося підключитися до сервера (вичерпано час очікування)"
                    : "Сервер перестав передавати дані (з'єднання зависло)";
        }
        if (e instanceof UnknownHostException) {
            return "Не вдалося знайти сервер, перевірте адресу та інтернет-з'єднання";
        }
        if (e instanceof ConnectException) {
            return "Сервер відмовив у з'єднанні";
        }
        if (e instanceof SSLException) {
            return "Помилка захищеного з'єднання (HTTPS)";
        }
        if (e instanceof SocketException) {
            String message = lower(e.getMessage());
            return message.contains("reset") ? "З'єднання розірвано сервером" : "З'єднання перервано";
        }
        if (e instanceof AccessDeniedException) {
            return "Немає доступу до файлу або папки: " + e.getMessage();
        }
        if (e instanceof FileSystemException) {
            String message = lower(e.getMessage());
            if (message.contains("space")) {
                return "Недостатньо місця на диску";
            }
            return "Помилка запису на диск: " + e.getMessage();
        }
        if (e instanceof InvalidPathException) {
            return "Некоректний шлях збереження";
        }
        String message = e.getMessage();
        return message != null && !message.isBlank() ? message : e.getClass().getSimpleName();
    }

    public static String http(int code) {
        return switch (code) {
            case 401, 403 -> "Доступ до файлу заборонено (HTTP " + code + ")";
            case 404 -> "Файл не знайдено на сервері (HTTP 404)";
            case 429 -> "Сервер обмежив кількість запитів (HTTP 429): зачекайте або зменште кількість з'єднань на файл";
            default -> code >= 500
                    ? "Помилка на боці сервера (HTTP " + code + ")"
                    : "Сервер повернув HTTP " + code;
        };
    }

    private static String lower(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT);
    }
}
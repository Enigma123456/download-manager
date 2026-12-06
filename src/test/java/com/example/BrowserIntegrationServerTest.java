package com.example;

import com.example.integration.BrowserIntegrationServer;
import com.example.model.DownloadStatus;
import com.example.service.DownloadManager;
import com.example.support.InMemoryDownloadRepository;
import com.example.support.TestHttpServer;
import com.example.support.Wait;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сервер, який приймає посилання від розширень браузера. */
public class BrowserIntegrationServerTest {
    private TestHttpServer files;
    private InMemoryDownloadRepository repository;
    private DownloadManager manager;
    private BrowserIntegrationServer server;
    private HttpClient client;
    private Path dir;

    @BeforeEach
    public void setUp() throws IOException {
        files = new TestHttpServer();
        repository = new InMemoryDownloadRepository();
        manager = new DownloadManager(repository);
        dir = Files.createTempDirectory("dm-browser-test");
        server = new BrowserIntegrationServer(manager, dir::toString, 0);   // порт 0: будь-який вільний
        server.start();
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    public void tearDown() {
        server.stop();
        manager.shutdown();
        files.close();
    }

    private HttpResponse<String> post(String body, boolean withHeader) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getPort() + "/add"))
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (withHeader) {
            request.header(BrowserIntegrationServer.REQUIRED_HEADER, "1");
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    public void pingAnswersSoExtensionCanCheckThatAppIsRunning() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getPort() + "/ping")).build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals(200, response.statusCode());
    }

    @Test
    public void addedUrlIsDownloadedIntoConfiguredDirectory() throws Exception {
        HttpResponse<String> response = post("{\"url\":\"" + files.url("/file.bin") + "\"}", true);

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("\"status\":\"added\""), response.body());
        assertEquals(1, manager.getTasks().size());
        var task = manager.getTasks().get(0);
        Wait.until("завершення", () -> task.getStatus() == DownloadStatus.COMPLETED, 15_000);
        assertArrayEquals(TestHttpServer.DATA, Files.readAllBytes(Path.of(task.getSavePath())));
        assertEquals(dir.toString(), Path.of(task.getSavePath()).getParent().toString());
    }

    @Test
    public void requestWithoutRequiredHeaderIsRejected() throws Exception {
        HttpResponse<String> response = post("{\"url\":\"" + files.url("/file.bin") + "\"}", false);

        assertEquals(403, response.statusCode());
        assertEquals(0, manager.getTasks().size(), "сторонній сайт не може додати завантаження");
    }

    @Test
    public void invalidOrUnsupportedUrlsAreRejected() throws Exception {
        assertEquals(400, post("{\"url\":\"ftp://example.com/file\"}", true).statusCode());
        assertEquals(400, post("{\"url\":\"not a url\"}", true).statusCode());
        assertEquals(400, post("{\"other\":1}", true).statusCode());
        assertEquals(400, post("", true).statusCode());
        assertEquals(0, manager.getTasks().size());
    }

    @Test
    public void onlyPostIsAllowedForAdd() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getPort() + "/add")).GET().build();

        assertEquals(405, client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode());
    }

    @Test
    public void extractsUrlFromJson() {
        assertEquals("https://a.com/x?y=1&z=2", BrowserIntegrationServer.extractUrl("{\"url\":\"https://a.com/x?y=1&z=2\"}"));
        assertEquals("https://a.com/x", BrowserIntegrationServer.extractUrl("{ \"id\": 5, \"url\" : \"https:\\/\\/a.com\\/x\" }"));
        assertNull(BrowserIntegrationServer.extractUrl("{\"link\":\"x\"}"));
        assertNull(BrowserIntegrationServer.extractUrl(null));
    }
}

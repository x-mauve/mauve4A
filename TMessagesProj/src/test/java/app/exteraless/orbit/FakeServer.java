package app.exteraless.orbit;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Answers requests from a queue and records what was asked and how long the client slept. */
final class FakeServer {

    final List<Request> requests = new ArrayList<>();
    final List<Long> sleeps = new ArrayList<>();
    /** Runs before each answer, while the request is on its way. */
    Runnable onRequest = () -> {};
    private final ArrayDeque<Response.Builder> answers = new ArrayDeque<>();

    FakeServer answer(int status, String body, String... headers) {
        Response.Builder response = new Response.Builder()
                .protocol(Protocol.HTTP_1_1)
                .code(status)
                .message("test")
                .body(ResponseBody.create(body, OrbitHttp.JSON));
        for (int i = 0; i < headers.length; i += 2) {
            response.header(headers[i], headers[i + 1]);
        }
        answers.add(response);
        return this;
    }

    OrbitHttp http() {
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            requests.add(chain.request());
            onRequest.run();
            return answers.remove().request(chain.request()).build();
        }).build();
        return new OrbitHttp("https://orbit.test/", "Mauve/1.0.0 (10200; Android 34)", client, sleeps::add);
    }
}

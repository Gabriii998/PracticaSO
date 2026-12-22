package deim.urv.cat.homework2.client;

/** Builds a client outside the container, for tests of other packages. */
public final class PromptClients {

    private PromptClients() {
    }

    public static PromptRestClient open(String baseUrl) {
        PromptRestClient client = new PromptRestClient();
        client.baseUrl = baseUrl;
        client.open();
        return client;
    }
}

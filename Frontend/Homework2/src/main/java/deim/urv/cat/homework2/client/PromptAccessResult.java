package deim.urv.cat.homework2.client;

import deim.urv.cat.homework2.model.PromptCardDTO;

/** What the Backend answered when one prompt was requested. */
public final class PromptAccessResult {

    public enum Status {
        FOUND, UNAUTHORIZED, NOT_FOUND
    }

    private final Status status;
    private final PromptCardDTO prompt;

    private PromptAccessResult(Status status, PromptCardDTO prompt) {
        this.status = status;
        this.prompt = prompt;
    }

    static PromptAccessResult found(PromptCardDTO prompt) {
        return new PromptAccessResult(Status.FOUND, prompt);
    }

    static PromptAccessResult unauthorized() {
        return new PromptAccessResult(Status.UNAUTHORIZED, null);
    }

    static PromptAccessResult notFound() {
        return new PromptAccessResult(Status.NOT_FOUND, null);
    }

    public Status getStatus() {
        return status;
    }

    /** Null unless the status is FOUND. */
    public PromptCardDTO getPrompt() {
        return prompt;
    }
}

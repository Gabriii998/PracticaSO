package deim.urv.cat.homework2.model;

import jakarta.json.bind.annotation.JsonbProperty;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** One prompt of the catalog. */
public class PromptCardDTO {

    static final int MAX_WORDS = 30;
    static final String PRIVATE_FALLBACK = "Private prompt — log in to view details.";
    static final String NO_DESCRIPTION = "No description available.";

    private Long id;
    private String title;
    private String description;
    // "private" is a reserved word, so it cannot be a property name in EL.
    @JsonbProperty("private")
    private boolean restricted;
    private List<String> tags = new ArrayList<>();
    private AuthorDTO author;
    private String creationDate;

    /** The description cut to MAX_WORDS words, or a fallback text when there is none. */
    public String getBriefDescription() {
        if (description == null || description.trim().isEmpty()) {
            return restricted ? PRIVATE_FALLBACK : NO_DESCRIPTION;
        }
        String[] words = description.trim().split("\\s+");
        if (words.length <= MAX_WORDS) {
            return String.join(" ", words);
        }
        return String.join(" ", Arrays.copyOf(words, MAX_WORDS)) + "…";
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public boolean isRestricted() {
        return restricted;
    }

    public void setRestricted(boolean restricted) {
        this.restricted = restricted;
    }

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags == null ? new ArrayList<>() : tags;
    }

    public AuthorDTO getAuthor() {
        return author;
    }

    public void setAuthor(AuthorDTO author) {
        this.author = author;
    }

    public String getCreationDate() {
        return creationDate;
    }

    public void setCreationDate(String creationDate) {
        this.creationDate = creationDate;
    }
}

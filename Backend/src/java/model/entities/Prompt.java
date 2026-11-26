package model.entities;

import java.io.Serializable;
import java.util.Date;
import java.util.List;
import jakarta.json.bind.annotation.JsonbTransient;
import jakarta.json.bind.annotation.JsonbTypeDeserializer;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Temporal;
import jakarta.persistence.TemporalType;
import jakarta.xml.bind.annotation.XmlRootElement;

/**
 * Prompt entity managed by the REST backend.
 */
@Entity
@XmlRootElement
public class Prompt implements Serializable {
    private static final long serialVersionUID = 1L;

    @Id
    @SequenceGenerator(name = "Prompt_Gen", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "Prompt_Gen")
    private Long id;

    private String title;
    private String description;

    // Prompt templates are long; the default VARCHAR(255) would reject them.
    @Column(length = 4000)
    private String template;

    private boolean isPrivate;

    @ElementCollection
    private List<String> tags;

    @Temporal(TemporalType.TIMESTAMP)
    private Date creationDate;

    // Owning side of Customer 1-N Prompt: holds the foreign key.
    @ManyToOne(optional = false)
    private Customer author;

    // Owning side of Prompt N-M Tool: defines the join table PROMPT_TOOL.
    @ManyToMany
    private List<Tool> tools;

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

    public String getTemplate() {
        return template;
    }

    public void setTemplate(String template) {
        this.template = template;
    }

    public boolean isPrivate() {
        return isPrivate;
    }

    // Only the JSON literals true/false are accepted (see StrictBooleanDeserializer).
    @JsonbTypeDeserializer(StrictBooleanDeserializer.class)
    public void setPrivate(boolean isPrivate) {
        this.isPrivate = isPrivate;
    }

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags;
    }

    public Date getCreationDate() {
        return creationDate;
    }

    public void setCreationDate(Date creationDate) {
        this.creationDate = creationDate;
    }

    public Customer getAuthor() {
        return author;
    }

    public void setAuthor(Customer author) {
        this.author = author;
    }

    // Read from the request JSON but not written in responses:
    // tools are served by GET /prompt/{id}/tools.
    @JsonbTransient
    public List<Tool> getTools() {
        return tools;
    }

    public void setTools(List<Tool> tools) {
        this.tools = tools;
    }
}

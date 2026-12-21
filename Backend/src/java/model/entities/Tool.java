package model.entities;

import java.io.Serializable;
import java.util.Date;
import java.util.List;
import jakarta.json.bind.annotation.JsonbTransient;
import jakarta.json.bind.annotation.JsonbTypeDeserializer;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Temporal;
import jakarta.persistence.TemporalType;
import jakarta.xml.bind.annotation.XmlRootElement;

/**
 * Python entity managed by the REST backend.
 */
@Entity
@XmlRootElement
public class Tool implements Serializable {
    private static final long serialVersionUID = 1L;

    @Id
    @SequenceGenerator(name = "Tool_Gen", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "Tool_Gen")
    private Long id;

    private String name;
    private String description;

    // LANGUAGE is a reserved word in Derby.
    @Column(name = "LANG")
    private String language;

    @Lob
    private String code;

    private String version;
    private boolean isPrivate;

    @Temporal(TemporalType.TIMESTAMP)
    private Date creationDate;

    // Owning side of Customer 1-N Tool: holds the foreign key.
    @ManyToOne(optional = false)
    private Customer author;

    // Inverse side of Prompt N-M Tool.
    @ManyToMany(mappedBy = "tools")
    @JsonbTransient
    private List<Prompt> prompts;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    // Accepted in POST bodies (setter) but never written in responses: the API
    // distinguishes private resources by their reduced content, not by a flag.
    @JsonbTransient
    public boolean isPrivate() {
        return isPrivate;
    }

    // Only the JSON literals true/false are accepted (see StrictBooleanDeserializer).
    @JsonbTypeDeserializer(StrictBooleanDeserializer.class)
    public void setPrivate(boolean isPrivate) {
        this.isPrivate = isPrivate;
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

    public List<Prompt> getPrompts() {
        return prompts;
    }

    public void setPrompts(List<Prompt> prompts) {
        this.prompts = prompts;
    }
}

package model.entities;

import authn.Credentials;
import java.io.Serializable;
import java.util.List;
import jakarta.json.bind.annotation.JsonbTransient;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.xml.bind.annotation.XmlRootElement;

/**
 * Registered user that owns prompts and tools.
 */
@Entity
@XmlRootElement
public class Customer implements Serializable {
    private static final long serialVersionUID = 1L;

    @Id
    @SequenceGenerator(name = "Customer_Gen", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "Customer_Gen")
    private Long id;

    private String name;
    private String email;

    // Username/password live in Credentials (checked by RESTRequestFilter);
    // never serialized, so the password cannot leak through the API.
    @OneToOne(optional = false)
    @JsonbTransient
    private Credentials credentials;

    // Inverse sides: the foreign key is in PROMPT / TOOL (field "author").
    @OneToMany(mappedBy = "author")
    @JsonbTransient
    private List<Prompt> prompts;

    @OneToMany(mappedBy = "author")
    @JsonbTransient
    private List<Tool> tools;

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

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    // Exposed in JSON so clients know the value for the ?author= filter.
    public String getUsername() {
        return credentials == null ? null : credentials.getUsername();
    }

    public Credentials getCredentials() {
        return credentials;
    }

    public void setCredentials(Credentials credentials) {
        this.credentials = credentials;
    }

    public List<Prompt> getPrompts() {
        return prompts;
    }

    public void setPrompts(List<Prompt> prompts) {
        this.prompts = prompts;
    }

    public List<Tool> getTools() {
        return tools;
    }

    public void setTools(List<Tool> tools) {
        this.tools = tools;
    }
}

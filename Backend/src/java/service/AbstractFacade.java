/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package service;

import authn.Credentials;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import jakarta.persistence.EntityManager;

/**
 *
 * @author deim
 */
public abstract class AbstractFacade<T> {

    private Class<T> entityClass;

    public AbstractFacade(Class<T> entityClass) {
        this.entityClass = entityClass;
    }

    protected abstract EntityManager getEntityManager();

    /**
     * Checks an HTTP Basic "Authorization" header without rejecting the
     * request. Used by endpoints that are public unless the resource is
     * private (those cannot use @Secured, which always demands credentials).
     */
    protected boolean isAuthenticated(String authorization) {
        return authenticatedUsername(authorization) != null;
    }

    /**
     * Username behind a valid HTTP Basic "Authorization" header, or null when
     * the header is missing, malformed or the credentials are wrong. POST
     * methods use it to compare the authenticated user with the body author.
     */
    protected String authenticatedUsername(String authorization) {
        if (authorization == null || !authorization.startsWith("Basic ")) {
            return null;
        }
        String[] userPass;
        try {
            byte[] decoded = Base64.getDecoder().decode(authorization.substring(6).trim());
            userPass = new String(decoded, StandardCharsets.UTF_8).split(":", 2);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (userPass.length != 2) {
            return null;
        }
        List<Credentials> found = getEntityManager()
                .createNamedQuery("Credentials.findUser", Credentials.class)
                .setParameter("username", userPass[0])
                .getResultList();
        return !found.isEmpty() && found.get(0).getPassword().equals(userPass[1]) ? userPass[0] : null;
    }

    public void create(T entity) {
        getEntityManager().persist(entity);
    }

    public void edit(T entity) {
        getEntityManager().merge(entity);
    }

    public void remove(T entity) {
        getEntityManager().remove(getEntityManager().merge(entity));
    }

    public T find(Object id) {
        return getEntityManager().find(entityClass, id);
    }

    public List<T> findAll() {
        jakarta.persistence.criteria.CriteriaQuery cq = getEntityManager().getCriteriaBuilder().createQuery();
        cq.select(cq.from(entityClass));
        return getEntityManager().createQuery(cq).getResultList();
    }

    public List<T> findRange(int[] range) {
        jakarta.persistence.criteria.CriteriaQuery cq = getEntityManager().getCriteriaBuilder().createQuery();
        cq.select(cq.from(entityClass));
        jakarta.persistence.Query q = getEntityManager().createQuery(cq);
        q.setMaxResults(range[1] - range[0] + 1);
        q.setFirstResult(range[0]);
        return q.getResultList();
    }

    public int count() {
        jakarta.persistence.criteria.CriteriaQuery cq = getEntityManager().getCriteriaBuilder().createQuery();
        jakarta.persistence.criteria.Root<T> rt = cq.from(entityClass);
        cq.select(getEntityManager().getCriteriaBuilder().count(rt));
        jakarta.persistence.Query q = getEntityManager().createQuery(cq);
        return ((Long) q.getSingleResult()).intValue();
    }
    
}

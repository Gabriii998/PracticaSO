package deim.urv.cat.homework2.web;

import deim.urv.cat.homework2.session.UserSession;
import jakarta.inject.Inject;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.ext.Provider;

/**
 * Keeps pages of a logged-in user out of the browser and proxy caches, so they
 * cannot be shown again after logout.
 */
@Provider
public class NoStoreFilter implements ContainerResponseFilter {

    @Inject UserSession userSession;

    @Override
    public void filter(ContainerRequestContext request, ContainerResponseContext response) {
        if (userSession.isAuthenticated()) {
            response.getHeaders().putSingle(HttpHeaders.CACHE_CONTROL, "no-store");
        }
    }
}

<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:url var="catalogUrl" value="/mvc/prompts"/>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Prompt catalog</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/resources/css/bootstrap.min.css">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/resources/css/styles.css">
</head>
<body>
<%@ include file="fragments/header.jspf" %>

<main class="container py-3">
    <h1 class="h4 mb-3">Public prompts</h1>

    <form class="filter-bar mb-3" method="get" action="${catalogUrl}">
        <div>
            <label class="form-label" for="author">Author</label>
            <input class="form-control" type="text" id="author" name="author"
                   value="<c:out value='${selectedAuthor}'/>" placeholder="Exact username" autocapitalize="none">
        </div>
        <div>
            <label class="form-label" for="tag">Tag</label>
            <select class="form-select" id="tag" name="tag">
                <option value="">All tags</option>
                <c:set var="tagListed" value="${false}"/>
                <c:forEach var="tag" items="${availableTags}">
                    <c:if test="${tag == selectedTag}"><c:set var="tagListed" value="${true}"/></c:if>
                    <option value="<c:out value='${tag}'/>" ${tag == selectedTag ? 'selected' : ''}><c:out value="${tag}"/></option>
                </c:forEach>
                <%-- Keeps a filter typed in the URL visible even if no prompt has that tag. --%>
                <c:if test="${not empty selectedTag and not tagListed}">
                    <option value="<c:out value='${selectedTag}'/>" selected><c:out value="${selectedTag}"/></option>
                </c:if>
            </select>
        </div>
        <div class="filter-actions">
            <button class="btn btn-primary" type="submit">Filter</button>
            <a class="btn btn-outline-secondary" href="${catalogUrl}">Clear</a>
        </div>
    </form>

    <c:choose>
        <c:when test="${not empty errorMessage}">
            <div class="alert alert-danger" role="alert"><c:out value="${errorMessage}"/></div>
        </c:when>
        <c:when test="${empty catalogPage.items}">
            <div class="alert alert-info" role="status">
                No prompts found for the selected filters.
                <c:if test="${catalogPage.currentPage > 1}">
                    <c:url var="firstUrl" value="/mvc/prompts">
                        <c:if test="${not empty selectedAuthor}"><c:param name="author" value="${selectedAuthor}"/></c:if>
                        <c:if test="${not empty selectedTag}"><c:param name="tag" value="${selectedTag}"/></c:if>
                        <c:param name="page" value="1"/>
                    </c:url>
                    <a class="alert-link" href="<c:out value='${firstUrl}'/>">Go to page 1</a>
                </c:if>
            </div>
        </c:when>
        <c:otherwise>
            <ul class="prompt-list">
                <c:forEach var="prompt" items="${catalogPage.items}">
                    <li class="prompt-item">
                        <div class="prompt-heading">
                            <h2 class="h6 mb-0">
                                <c:url var="promptUrl" value="/mvc/prompts/${prompt.id}"/>
                                <a class="prompt-title" href="<c:out value='${promptUrl}'/>"><c:out value="${prompt.title}"/></a>
                            </h2>
                            <c:choose>
                                <c:when test="${prompt.restricted}">
                                    <span class="visibility visibility-private"><span aria-hidden="true">&#128274;</span> Private</span>
                                </c:when>
                                <c:otherwise>
                                    <span class="visibility visibility-public"><span aria-hidden="true">&#127760;</span> Public</span>
                                </c:otherwise>
                            </c:choose>
                        </div>
                        <p class="prompt-description"><c:out value="${prompt.briefDescription}"/></p>
                        <div class="prompt-meta">
                            <span>by <c:out value="${prompt.author.username}" default="unknown"/></span>
                            <c:forEach var="tag" items="${prompt.tags}">
                                <span class="badge text-bg-secondary"><c:out value="${tag}"/></span>
                            </c:forEach>
                        </div>
                    </li>
                </c:forEach>
            </ul>

            <c:url var="previousUrl" value="/mvc/prompts">
                <c:if test="${not empty selectedAuthor}"><c:param name="author" value="${selectedAuthor}"/></c:if>
                <c:if test="${not empty selectedTag}"><c:param name="tag" value="${selectedTag}"/></c:if>
                <c:param name="page" value="${catalogPage.currentPage - 1}"/>
            </c:url>
            <c:url var="nextUrl" value="/mvc/prompts">
                <c:if test="${not empty selectedAuthor}"><c:param name="author" value="${selectedAuthor}"/></c:if>
                <c:if test="${not empty selectedTag}"><c:param name="tag" value="${selectedTag}"/></c:if>
                <c:param name="page" value="${catalogPage.currentPage + 1}"/>
            </c:url>
            <nav aria-label="Catalog pagination">
                <ul class="pagination justify-content-center mt-3">
                    <c:choose>
                        <c:when test="${catalogPage.hasPrevious}">
                            <li class="page-item"><a class="page-link" rel="prev" href="<c:out value='${previousUrl}'/>">Previous</a></li>
                        </c:when>
                        <c:otherwise>
                            <li class="page-item disabled"><span class="page-link">Previous</span></li>
                        </c:otherwise>
                    </c:choose>
                    <li class="page-item disabled">
                        <span class="page-link">Page ${catalogPage.currentPage} of ${catalogPage.totalPages}</span>
                    </li>
                    <c:choose>
                        <c:when test="${catalogPage.hasNext}">
                            <li class="page-item"><a class="page-link" rel="next" href="<c:out value='${nextUrl}'/>">Next</a></li>
                        </c:when>
                        <c:otherwise>
                            <li class="page-item disabled"><span class="page-link">Next</span></li>
                        </c:otherwise>
                    </c:choose>
                </ul>
            </nav>
        </c:otherwise>
    </c:choose>
</main>

<%@ include file="fragments/footer.jspf" %>
</body>
</html>

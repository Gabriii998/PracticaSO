<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Login</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/resources/css/bootstrap.min.css">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/resources/css/styles.css">
</head>
<body>
<%@ include file="fragments/header.jspf" %>

<main class="container py-3">
    <c:if test="${not empty infoMessage}">
        <div class="alert alert-warning" role="status"><c:out value="${infoMessage}"/></div>
    </c:if>
    <c:if test="${not empty errorMessage}">
        <div class="alert alert-danger" role="alert"><c:out value="${errorMessage}"/></div>
    </c:if>

    <div class="row justify-content-center">
        <div class="col-12 col-sm-8 col-md-6 col-lg-4">
            <div class="card">
                <div class="card-body">
                    <h1 class="h4 mb-3">Log in</h1>
                    <form method="post" action="${pageContext.request.contextPath}/mvc/login">
                        <div class="mb-3">
                            <label class="form-label" for="username">Username</label>
                            <input class="form-control" type="text" id="username" name="username"
                                   value="<c:out value='${username}'/>" autocomplete="username"
                                   autocapitalize="none" required>
                        </div>
                        <div class="mb-3">
                            <label class="form-label" for="password">Password</label>
                            <input class="form-control" type="password" id="password" name="password"
                                   autocomplete="current-password" required>
                        </div>
                        <input type="hidden" name="${mvc.csrf.name}" value="${mvc.csrf.token}"/>
                        <c:if test="${not empty returnUrl}">
                            <input type="hidden" name="returnUrl" value="<c:out value='${returnUrl}'/>"/>
                        </c:if>
                        <button class="btn btn-primary w-100" type="submit">Log in</button>
                    </form>
                </div>
            </div>
        </div>
    </div>
</main>

<%@ include file="fragments/footer.jspf" %>
</body>
</html>

<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Prompt</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/resources/css/bootstrap.min.css">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/resources/css/styles.css">
</head>
<body>
<%@ include file="fragments/header.jspf" %>

<main class="container py-3">
    <div class="alert alert-warning" role="alert"><c:out value="${errorMessage}"/></div>
    <a href="${pageContext.request.contextPath}/mvc/prompts">Back to the catalog</a>
</main>

<%@ include file="fragments/footer.jspf" %>
</body>
</html>
